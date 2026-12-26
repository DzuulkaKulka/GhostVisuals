package com.astravisuals.client.hud;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * A tiny client for the Linux session bus (D-Bus), just enough to call methods with text arguments and read
 * the answer. It has no Minecraft code in it, so it can be tested on its own.
 */
final class DBus implements Closeable {

    private static final int MAX_MESSAGE = 16 * 1024 * 1024;
    private static final int CALL = 1, RETURN = 2, ERROR = 3;

    private final SocketChannel channel;
    private final Map<Integer, CompletableFuture<List<Object>>> waiting = new ConcurrentHashMap<>();
    private int serial;
    private volatile boolean closed;

    private DBus(SocketChannel channel) {
        this.channel = channel;
    }

    /** Connects to the session bus of the current user. */
    static DBus connect() throws IOException {
        IOException last = null;
        for (Path path : addresses()) {
            for (boolean named : new boolean[]{true, false}) {
                SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
                DBus bus = new DBus(channel);
                try {
                    channel.connect(UnixDomainSocketAddress.of(path));
                    bus.login(named ? uid() : "");
                    Thread reader = new Thread(bus::readLoop, "astravisuals-dbus");
                    reader.setDaemon(true);
                    reader.start();
                    bus.call("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "Hello");
                    return bus;
                } catch (IOException | RuntimeException e) {
                    last = e instanceof IOException io ? io : new IOException(e);
                    bus.close();
                }
            }
        }
        throw last != null ? last : new IOException("No session bus");
    }

    /** Socket files to try; abstract sockets cannot be opened from Java, the standard file is used then. */
    static List<Path> addresses() {
        List<Path> out = new ArrayList<>();
        String address = System.getenv("DBUS_SESSION_BUS_ADDRESS");
        if (address != null) {
            for (String one : address.split(";")) {
                if (!one.startsWith("unix:")) continue;
                for (String part : one.substring(5).split(",")) {
                    if (part.startsWith("path=")) {
                        add(out, URLDecoder.decode(part.substring(5).replace("+", "%2B"), StandardCharsets.UTF_8));
                    }
                }
            }
        }
        String runtime = System.getenv("XDG_RUNTIME_DIR");
        if (runtime != null && !runtime.isBlank()) add(out, runtime + "/bus");
        String uid = uid();
        if (!uid.isEmpty()) add(out, "/run/user/" + uid + "/bus");
        return out;
    }

    private static void add(List<Path> out, String name) {
        try {
            Path path = Path.of(name);
            if (!out.contains(path) && Files.exists(path)) out.add(path);
        } catch (RuntimeException ignored) {
        }
    }

    static String uid() {
        try {
            return String.valueOf(Files.getAttribute(Path.of("/proc/self"), "unix:uid"));
        } catch (Exception e) {
            return "";
        }
    }

    // ── Login ─────────────────────────────────────────────────────────

    private void login(String uid) throws IOException {
        StringBuilder hex = new StringBuilder();
        for (byte b : uid.getBytes(StandardCharsets.US_ASCII)) hex.append(String.format("%02x", b));
        send(("\0AUTH EXTERNAL" + (hex.isEmpty() ? "" : " " + hex) + "\r\n").getBytes(StandardCharsets.US_ASCII));
        String answer = line();
        if (answer.startsWith("DATA")) {
            send("DATA\r\n".getBytes(StandardCharsets.US_ASCII));
            answer = line();
        }
        if (!answer.startsWith("OK")) throw new IOException("Session bus refused the login");
        send("BEGIN\r\n".getBytes(StandardCharsets.US_ASCII));
    }

    private String line() throws IOException {
        StringBuilder out = new StringBuilder();
        while (out.length() < 1024) {
            char c = (char) read(1).get();
            if (c == '\n') return out.toString().trim();
            out.append(c);
        }
        throw new IOException("Bad login answer");
    }

    // ── Calls ─────────────────────────────────────────────────────────

    /** Calls a method whose arguments are all text and returns the values of the answer. */
    List<Object> call(String to, String path, String face, String method, String... args) throws IOException {
        int id;
        CompletableFuture<List<Object>> answer = new CompletableFuture<>();
        synchronized (this) {
            id = ++serial;
            waiting.put(id, answer);
            if (closed) {
                waiting.remove(id);
                throw new EOFException("Session bus closed");
            }
            send(message(id, to, path, face, method, args));
        }
        try {
            return answer.get(1500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (Exception e) {
            throw new IOException(method + ": " + (e.getCause() != null ? e.getCause().getMessage() : "no answer"));
        } finally {
            waiting.remove(id);
        }
    }

    boolean isClosed() {
        return closed;
    }

    private static byte[] message(int id, String to, String path, String face, String method, String... args) {
        Writer body = new Writer();
        for (String arg : args) body.text(arg);

        Writer fields = new Writer();
        fields.field(1, "o", path);
        fields.field(2, "s", face);
        fields.field(3, "s", method);
        fields.field(6, "s", to);
        if (args.length > 0) fields.field(8, "g", "s".repeat(args.length));

        Writer out = new Writer();
        out.raw(new byte[]{'l', CALL, 0, 1});
        out.number(body.size());
        out.number(id);
        // the field list starts at byte 16, so its own padding is already right
        out.number(fields.size());
        out.raw(fields.bytes());
        out.align(8);
        out.raw(body.bytes());
        return out.bytes();
    }

    private static final class Writer {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        void align(int to) {
            while (out.size() % to != 0) out.write(0);
        }

        void raw(byte[] data) {
            out.writeBytes(data);
        }

        void number(int value) {
            align(4);
            raw(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array());
        }

        void text(String value) {
            byte[] data = value.getBytes(StandardCharsets.UTF_8);
            number(data.length);
            raw(data);
            out.write(0);
        }

        void field(int code, String type, String value) {
            align(8);
            out.write(code);
            signature(type);
            if (type.equals("g")) signature(value);
            else text(value);
        }

        private void signature(String value) {
            out.write(value.length());
            raw(value.getBytes(StandardCharsets.US_ASCII));
            out.write(0);
        }

        int size() {
            return out.size();
        }

        byte[] bytes() {
            return out.toByteArray();
        }
    }

    // ── Reading ───────────────────────────────────────────────────────

    private void readLoop() {
        try {
            while (!closed) readMessage();
        } catch (IOException | RuntimeException e) {
            // the bus went away or sent something broken: start over with a new connection
        } finally {
            close();
        }
    }

    private void readMessage() throws IOException {
        ByteBuffer head = read(16);
        ByteOrder order = head.get(0) == 'l' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
        head.order(order);
        int type = head.get(1);
        int bodyLength = head.getInt(4), fieldLength = head.getInt(12);
        if (bodyLength < 0 || fieldLength < 0 || bodyLength > MAX_MESSAGE || fieldLength > MAX_MESSAGE) {
            throw new IOException("Bad message size");
        }
        int padded = (fieldLength + 7) & ~7;
        ByteBuffer rest = read(padded + bodyLength).order(order);

        int reply = -1;
        String signature = "";
        Reader fields = new Reader(rest.slice(0, fieldLength).order(order));
        while (fields.in.hasRemaining()) {
            fields.align(8);
            if (!fields.in.hasRemaining()) break;
            int code = fields.in.get();
            Object value = fields.variant(0);
            if (code == 5 && value instanceof Number n) reply = n.intValue();
            if (code == 8) signature = String.valueOf(value);
        }
        if (type != RETURN && type != ERROR) return;
        CompletableFuture<List<Object>> answer = waiting.remove(reply);
        if (answer == null) return;
        try {
            Reader body = new Reader(rest.slice(padded, bodyLength).order(order));
            List<Object> values = new ArrayList<>();
            int[] at = {0};
            while (at[0] < signature.length()) values.add(body.value(signature, at, 0));
            if (type == ERROR) {
                answer.completeExceptionally(new IOException(values.isEmpty() ? "error" : String.valueOf(values.get(0))));
            } else {
                answer.complete(values);
            }
        } catch (RuntimeException e) {
            // one player with a broken answer must not end the connection for the others
            answer.completeExceptionally(new IOException("Unreadable answer"));
        }
    }

    private static final class Reader {
        private final ByteBuffer in;

        Reader(ByteBuffer in) {
            this.in = in;
        }

        void align(int to) {
            in.position(Math.min(in.limit(), (in.position() + to - 1) / to * to));
        }

        String text(int length) {
            if (length < 0 || length >= in.remaining()) throw new IllegalStateException("Bad text");
            byte[] data = new byte[length];
            in.get(data);
            in.get();
            return new String(data, StandardCharsets.UTF_8);
        }

        Object variant(int depth) {
            String type = text(in.get() & 255);
            return value(type, new int[]{0}, depth + 1);
        }

        Object value(String type, int[] at, int depth) {
            if (depth > 32) throw new IllegalStateException("Too deep");
            char c = type.charAt(at[0]++);
            switch (c) {
                case 'y': return in.get() & 255;
                case 'b': align(4); return in.getInt() != 0;
                case 'n': align(2); return in.getShort();
                case 'q': align(2); return in.getShort() & 0xFFFF;
                case 'i': case 'h': align(4); return in.getInt();
                case 'u': align(4); return in.getInt() & 0xFFFFFFFFL;
                case 'x': case 't': align(8); return in.getLong();
                case 'd': align(8); return in.getDouble();
                case 's': case 'o': align(4); return text(in.getInt());
                case 'g': return text(in.get() & 255);
                case 'v': return variant(depth);
                case '(': {
                    align(8);
                    List<Object> out = new ArrayList<>();
                    while (type.charAt(at[0]) != ')') out.add(value(type, at, depth + 1));
                    at[0]++;
                    return out;
                }
                case 'a': return array(type, at, depth);
                default: throw new IllegalStateException("Unknown type " + c);
            }
        }

        private Object array(String type, int[] at, int depth) {
            align(4);
            int length = in.getInt();
            int start = at[0];
            char first = type.charAt(start);
            if ("xtd({".indexOf(first) >= 0) align(8);
            if (length < 0 || length > in.remaining()) throw new IllegalStateException("Bad array");
            int end = in.position() + length;
            at[0] = skip(type, start);
            if (first == '{') {
                Map<Object, Object> out = new LinkedHashMap<>();
                while (in.position() < end) {
                    align(8);
                    int[] item = {start + 1};
                    Object key = value(type, item, depth + 1);
                    out.put(key, value(type, item, depth + 1));
                }
                return out;
            }
            List<Object> out = new ArrayList<>();
            while (in.position() < end) out.add(value(type, new int[]{start}, depth + 1));
            return out;
        }

        /** Position right after the one complete type that starts at {@code at}. */
        private static int skip(String type, int at) {
            while (type.charAt(at) == 'a') at++;
            int open = 0;
            do {
                char c = type.charAt(at++);
                if (c == '(' || c == '{') open++;
                if (c == ')' || c == '}') open--;
            } while (open > 0);
            return at;
        }
    }

    // ── Socket ────────────────────────────────────────────────────────

    private ByteBuffer read(int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) throw new EOFException();
        }
        return buffer.flip();
    }

    private void send(byte[] data) throws IOException {
        ByteBuffer buffer = ByteBuffer.wrap(data);
        while (buffer.hasRemaining()) channel.write(buffer);
    }

    @Override
    public void close() {
        closed = true;
        try {
            channel.close();
        } catch (IOException ignored) {
        }
        for (CompletableFuture<List<Object>> answer : waiting.values()) {
            answer.completeExceptionally(new EOFException("Session bus closed"));
        }
    }
}
