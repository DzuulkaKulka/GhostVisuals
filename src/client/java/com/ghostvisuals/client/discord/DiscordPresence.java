package com.ghostvisuals.client.discord;

import com.ghostvisuals.client.gui.Theme;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Discord Rich Presence over the local Discord connection (a pipe on Windows, a socket file on Linux and Mac). Shows "GhostVisuals" through the
 * activity name override, so no own Discord application is needed. The server, nick or song are sent
 * only when the player puts them in the text, see {@link DiscordText}.
 */
public final class DiscordPresence {

    /** Public application id of the MeteorDevelopment/discord-ipc example on GitHub. */
    private static final String CLIENT_ID = "932987954815696957";
    /**
     * Folder (with a trailing slash) that holds the animated icons default.gif, h000.gif ... h350.gif.
     * config/ghostvisuals/rpc.json {"iconBase": "https://.../"} overrides it.
     */
    private static final String ICON_BASE = "https://ghostvisuals.xyz/rpc-icons/v2/";
    private static final int OP_HANDSHAKE = 0, OP_FRAME = 1, OP_CLOSE = 2, OP_PING = 3, OP_PONG = 4;
    private static final long RETRY_MS = 15_000, REFRESH_MS = 30_000, MIN_GAP_MS = 5_000;

    private static final long STARTED = System.currentTimeMillis() / 1000;
    private static volatile DiscordText.Shown state;
    private static int ticks;
    private static boolean running;

    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    private static DiscordPipe pipe;
    private static String sent;
    private static long sentAt;

    private DiscordPresence() {
    }

    public static synchronized void start() {
        if (running) return;
        running = true;
        Thread thread = new Thread(DiscordPresence::loop, "Ghost Discord status");
        thread.setDaemon(true);
        thread.start();
    }

    /** Called from the client tick; only remembers what to show. */
    public static void tick(Minecraft mc) {
        if (!Theme.discordStatus()) state = null;
        else if (state == null || ticks++ % 20 == 0) state = DiscordText.current(mc);
    }

    private static void loop() {
        long nextConnect = 0;
        while (true) {
            try {
                long now = System.currentTimeMillis();
                if (!Theme.discordStatus()) {
                    // closing the pipe makes Discord drop the status
                    close();
                    nextConnect = 0;
                } else if (pipe == null) {
                    if (now >= nextConnect) {
                        nextConnect = now + RETRY_MS;
                        connect();
                    }
                } else {
                    DiscordText.Shown current = state;
                    boolean changed = current != null && !(current + iconFile()).equals(sent);
                    if (current != null && now - sentAt >= REFRESH_MS || changed && now - sentAt >= MIN_GAP_MS) {
                        publish(current);
                    }
                }
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                close();
                return;
            } catch (Exception e) {
                close(); // Discord closed or restarted; try again later
            }
        }
    }

    private static void connect() throws IOException {
        for (int i = 0; i < 10 && pipe == null; i++) {
            try {
                pipe = WINDOWS ? DiscordPipe.windows(i) : DiscordPipe.socket(i);
            } catch (IOException ignored) {
                // no Discord on this slot
            }
        }
        if (pipe == null) return;
        JsonObject hello = new JsonObject();
        hello.addProperty("v", 1);
        hello.addProperty("client_id", CLIENT_ID);
        write(OP_HANDSHAKE, hello.toString());
        read();
        sent = null;
        sentAt = 0;
    }

    /** Icon file that matches the Appearance colour: one GIF per 10 degrees of hue, plus the neutral default. */
    static String iconFile() {
        float hue = Theme.getAccentHue();
        if (hue < 0f) return "default.gif";
        return String.format(java.util.Locale.ROOT, "h%03d.gif", (Math.round(hue / 10f) % 36) * 10);
    }

    private static String iconBase() {
        String own = DiscordText.iconBase();
        return own == null ? ICON_BASE : own;
    }

    /** Seconds since the game started, for the preview. */
    public static long played() {
        return System.currentTimeMillis() / 1000 - STARTED;
    }

    private static JsonObject activity(DiscordText.Shown current) {
        JsonObject activity = new JsonObject();
        activity.addProperty("name", current.name());
        activity.addProperty("type", 0);
        activity.addProperty("status_display_type", 0);
        if (!current.first().isEmpty()) activity.addProperty("details", current.first());
        if (!current.second().isEmpty()) activity.addProperty("state", current.second());
        if (current.time()) {
            JsonObject timestamps = new JsonObject();
            timestamps.addProperty("start", STARTED);
            activity.add("timestamps", timestamps);
        }
        String base = iconBase();
        if (!base.isEmpty()) {
            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", base + (base.endsWith("/") ? "" : "/") + iconFile());
            assets.addProperty("large_text", "GhostVisuals");
            activity.add("assets", assets);
        }

        if (current.button()) {
            JsonObject button = new JsonObject();
            button.addProperty("label", "Get GhostVisuals");
            button.addProperty("url", "https://ghostvisuals.xyz");
            com.google.gson.JsonArray buttons = new com.google.gson.JsonArray();
            buttons.add(button);
            activity.add("buttons", buttons);
        }
        return activity;
    }

    private static void publish(DiscordText.Shown current) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        args.add("activity", activity(current));

        JsonObject frame = new JsonObject();
        frame.addProperty("cmd", "SET_ACTIVITY");
        frame.addProperty("nonce", UUID.randomUUID().toString());
        frame.add("args", args);
        write(OP_FRAME, frame.toString());
        read();
        sent = current + iconFile();
        sentAt = System.currentTimeMillis();
    }

    private static void write(int op, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(op).putInt(body.length).put(body);
        pipe.write(buffer.array());
    }

    /** Reads one reply, answering keep-alive pings on the way. */
    private static void read() throws IOException {
        while (true) {
            byte[] header = new byte[8];
            pipe.readFully(header);
            ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            int op = buffer.getInt();
            int length = buffer.getInt();
            if (length < 0 || length > 65_536) throw new IOException("Bad Discord frame");
            byte[] body = new byte[length];
            pipe.readFully(body);
            if (op == OP_CLOSE) throw new IOException("Discord closed the connection");
            if (op != OP_PING) return;
            write(OP_PONG, new String(body, StandardCharsets.UTF_8));
        }
    }

    private static void close() {
        if (pipe == null) return;
        try {
            pipe.close();
        } catch (IOException ignored) {
        }
        pipe = null;
    }
}
