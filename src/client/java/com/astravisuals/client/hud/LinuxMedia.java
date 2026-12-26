package com.astravisuals.client.hud;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The Linux side of {@link MediaBridge}: asks the music players on the session bus (MPRIS, the standard that
 * Spotify, browsers, VLC and others use) what they play. It prints the same lines as the Windows helper, so the
 * rest of the mod does not know the difference. It has no Minecraft code in it, so it can be tested on its own.
 */
final class LinuxMedia implements Runnable {

    private static final String PREFIX = "org.mpris.MediaPlayer2.";
    private static final String OBJECT = "/org/mpris/MediaPlayer2";
    private static final String PLAYER = "org.mpris.MediaPlayer2.Player";
    private static final int MAX_COVER = 8 * 1024 * 1024, COVER_SIZE = 512;
    private static final long POLL_MS = 300, RETRY_MS = 10_000;

    private final Consumer<String> out;
    private final LinkedBlockingQueue<String> commands = new LinkedBlockingQueue<>(16);
    private volatile boolean stopping;

    /** The player shown now; it stays until another one starts to play. */
    private String current;
    private boolean currentPlaying;
    private String track = "";
    private volatile String wantedCover = "";

    // some players always report the same position, so the time is counted here for them
    private double lastReported = -1, base;
    private long baseNanos;

    LinuxMedia(Consumer<String> out) {
        this.out = out;
    }

    void start() {
        Thread thread = new Thread(this, "astravisuals-media");
        thread.setDaemon(true);
        thread.start();
    }

    void send(String command) {
        if (command.equals("quit")) stopping = true;
        commands.offer(command);
    }

    @Override
    public void run() {
        while (!stopping) {
            try (DBus bus = DBus.connect()) {
                while (!stopping && !bus.isClosed()) {
                    poll(bus);
                    String command = commands.poll(POLL_MS, TimeUnit.MILLISECONDS);
                    if (command != null) control(bus, command);
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                // no session bus here, or it was restarted: try again later
            }
            nothing();
            try {
                for (long waited = 0; waited < RETRY_MS && !stopping; waited += 250) Thread.sleep(250);
            } catch (InterruptedException e) {
                return;
            }
            commands.clear();
        }
    }

    private void control(DBus bus, String command) throws IOException {
        String method = switch (command) {
            case "prev" -> "Previous";
            case "toggle" -> "PlayPause";
            case "next" -> "Next";
            default -> null;
        };
        if (method == null || current == null) return;
        try {
            bus.call(current, OBJECT, PLAYER, method);
        } catch (IOException e) {
            if (bus.isClosed()) throw e; // otherwise this player just cannot do that
        }
    }

    // ── What is playing ───────────────────────────────────────────────

    private void poll(DBus bus) throws IOException {
        List<Object> answer = bus.call("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "ListNames");
        List<String> players = new ArrayList<>();
        for (Object name : (List<?>) answer.get(0)) {
            String text = String.valueOf(name);
            // playerctld only repeats what the real players say
            if (text.startsWith(PREFIX) && !text.equals(PREFIX + "playerctld")) players.add(text);
        }
        // Spotify first when a few of them play at once
        players.sort((a, b) -> Boolean.compare(b.contains(".spotify"), a.contains(".spotify")));
        if (current != null && players.remove(current)) players.add(0, current);

        String chosen = null;
        Map<?, ?> state = null;
        for (String player : players) {
            Map<?, ?> found = state(bus, player);
            if (found == null || title(found).isEmpty()) continue;
            if (chosen == null) {
                chosen = player;
                state = found;
            }
            if (status(found).equals("Playing")) {
                chosen = player;
                state = found;
                break;
            }
        }
        if (chosen == null || status(state).equals("Stopped")) {
            nothing();
            return;
        }
        if (!chosen.equals(current)) {
            current = chosen;
            track = "";
            lastReported = -1;
        }
        show(state);
    }

    private static Map<?, ?> state(DBus bus, String player) throws IOException {
        try {
            List<Object> all = bus.call(player, OBJECT, "org.freedesktop.DBus.Properties", "GetAll", PLAYER);
            return all.get(0) instanceof Map<?, ?> map ? map : null;
        } catch (IOException | RuntimeException e) {
            if (bus.isClosed()) throw new IOException(e);
            return null; // this one hangs or was just closed
        }
    }

    private void nothing() {
        current = null;
        track = "";
        wantedCover = "";
        lastReported = -1;
        out.accept("N|");
    }

    private void show(Map<?, ?> state) {
        Map<?, ?> data = metadata(state);
        String title = title(state), artist = artist(data), status = status(state);
        boolean playing = status.equals("Playing");
        double length = seconds(data.get("mpris:length"));
        double reported = seconds(state.get("Position"));

        long now = System.nanoTime();
        String key = current + "\n" + title + "\n" + artist + "\n" + text(data.get("mpris:trackid"));
        boolean fresh = !key.equals(track);
        track = key;
        if (fresh || reported != lastReported) {
            // a new song on a player that never moves its clock starts from zero
            base = fresh && reported == lastReported ? 0 : reported;
            baseNanos = now;
        } else if (currentPlaying) {
            base += (now - baseNanos) / 1e9;
            baseNanos = now;
        } else {
            baseNanos = now;
        }
        lastReported = reported;
        currentPlaying = playing;
        double position = length > 0 ? Math.min(base, length) : base;

        out.accept("M|" + b64(title) + "|" + b64(artist) + "|" + status);
        out.accept(String.format(Locale.ROOT, "P|%.3f|%.1f", position, length));

        String cover = text(data.get("mpris:artUrl"));
        if (cover.isEmpty()) {
            if (fresh || !wantedCover.isEmpty()) {
                wantedCover = "";
                out.accept("T|");
            }
        } else if (fresh || !wantedCover.endsWith("\n" + cover)) {
            wantedCover = now + "\n" + cover; // the time tells two requests for the same picture apart
            loadCover(wantedCover, cover);
        }
    }

    private static Map<?, ?> metadata(Map<?, ?> state) {
        return state.get("Metadata") instanceof Map<?, ?> map ? map : Map.of();
    }

    private static String title(Map<?, ?> state) {
        Map<?, ?> data = metadata(state);
        String title = text(data.get("xesam:title")).strip();
        if (!title.isEmpty()) return title;
        // a plain file without tags: show its name
        String url = text(data.get("xesam:url"));
        if (!url.startsWith("file:")) return "";
        try {
            String name = Path.of(URI.create(url)).getFileName().toString();
            int dot = name.lastIndexOf('.');
            return dot > 0 ? name.substring(0, dot) : name;
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String artist(Map<?, ?> data) {
        Object value = data.get("xesam:artist");
        if (value instanceof List<?> list) {
            List<String> names = new ArrayList<>();
            for (Object one : list) if (!text(one).isBlank()) names.add(text(one).strip());
            return String.join(", ", names);
        }
        return text(value).strip();
    }

    private static String status(Map<?, ?> state) {
        return text(state.get("PlaybackStatus"));
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    /** Microseconds from any kind of number, some players even send them as text. */
    private static double seconds(Object value) {
        try {
            double number = value instanceof Number n ? n.doubleValue() : value == null ? 0 : Double.parseDouble(value.toString());
            return Double.isFinite(number) && number > 0 && number < 1e13 ? number / 1e6 : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String b64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    // ── Cover ─────────────────────────────────────────────────────────

    private void loadCover(String wanted, String url) {
        Thread thread = new Thread(() -> {
            String line = "T|";
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    line = "T|" + Base64.getEncoder().encodeToString(png(fetch(url)));
                    break;
                } catch (Exception | LinkageError e) {
                    // the browser may still be writing the picture
                    try {
                        Thread.sleep(400);
                    } catch (InterruptedException stop) {
                        return;
                    }
                }
                if (!wanted.equals(wantedCover)) return;
            }
            if (wanted.equals(wantedCover)) out.accept(line);
        }, "astravisuals-cover");
        thread.setDaemon(true);
        thread.start();
    }

    private static byte[] fetch(String url) throws Exception {
        if (url.startsWith("data:")) {
            int comma = url.indexOf(',');
            if (comma < 0 || !url.substring(0, comma).endsWith(";base64")) throw new IOException("Unknown cover");
            return Base64.getDecoder().decode(url.substring(comma + 1));
        }
        if (url.startsWith("file:") || url.startsWith("/")) {
            Path file = url.startsWith("/") ? Path.of(url) : Path.of(URI.create(url));
            if (!Files.isRegularFile(file)) throw new IOException("No cover file");
            try (InputStream in = Files.newInputStream(file)) {
                return limited(in);
            }
        }
        // old Spotify versions give an address that no longer has the picture
        if (url.startsWith("https://open.spotify.com/image/")) url = "https://i.scdn.co/image/" + url.substring(31);
        if (!url.startsWith("https://")) throw new IOException("Unknown cover");
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpResponse<InputStream> answer = client.send(HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = answer.body()) {
                if (answer.statusCode() != 200) throw new IOException("No cover");
                return limited(in);
            }
        }
    }

    private static byte[] limited(InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_COVER + 1);
        if (data.length == 0 || data.length > MAX_COVER) throw new IOException("Bad cover size");
        return data;
    }

    /** The game only reads PNG, covers are mostly JPEG. */
    static byte[] png(byte[] data) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("Unknown picture");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if ((long) w * h > 40_000_000L) throw new IOException("Cover too big");
                BufferedImage image = reader.read(0);
                double scale = Math.min(1, COVER_SIZE / (double) Math.max(w, h));
                int nw = Math.max(1, (int) Math.round(w * scale)), nh = Math.max(1, (int) Math.round(h * scale));
                BufferedImage small = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
                var g = small.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(image, 0, 0, nw, nh, null);
                g.dispose();
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(small, "png", png);
                return png.toByteArray();
            } finally {
                reader.dispose();
            }
        }
    }
}
