package com.ghostvisuals.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.ghostvisuals.GhostMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Reads what the system is playing: on Windows from System Media Transport Controls (with the master output
 * level), on Linux from the MPRIS players through {@link LinuxMedia}. Does nothing on other systems.
 * <p>
 * On Windows a single PowerShell process runs the bundled script {@code assets/ghostvisuals/media.ps1}. No user input is
 * ever passed to it. It prints one line per update: {@code L|peak}, {@code M|title|artist|status},
 * {@code T|png-base64} and {@code N|}. The game only sends {@code prev}, {@code toggle}, {@code next}
 * and {@code quit}.
 */
public final class MediaBridge {

    private static final MediaBridge INSTANCE = new MediaBridge();

    public static MediaBridge get() {
        return INSTANCE;
    }

    private volatile boolean started;
    private volatile boolean stopping;
    private int restarts;
    private volatile boolean available;
    private Process process;
    private OutputStream stdin;
    private LinuxMedia linux;

    private volatile String title = "";
    private volatile String artist = "";
    /** TikTok keeps one title for every video, so Windows never sends a fresh picture for it. */
    private volatile boolean tiktok;
    private static final Identifier TIKTOK_COVER =
            Identifier.fromNamespaceAndPath("ghostvisuals", "textures/media/tiktok.png");
    private volatile boolean playing;
    private volatile boolean hasSession;
    private volatile float level;
    private volatile float position;
    private volatile float duration;
    private volatile long positionNanos;
    private int tint = 0xFFF6F6F6;
    private volatile byte[] pendingThumb;
    private volatile boolean thumbCleared;

    private Identifier thumbId;
    private int thumbCounter;

    private MediaBridge() {}

    // ── Lifecycle ─────────────────────────────────────────────────────

    public synchronized void start() {
        if (started) return;
        started = true;
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("linux")) {
            linux = new LinuxMedia(this::handle);
            available = true;
            linux.start();
            return;
        }
        if (!os.contains("win")) return;
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
        launch();
    }

    /** If the helper dies it is started again, waiting longer each time and giving up after a few quick failures. */
    private void ended(Process p, long startedNanos) {
        synchronized (this) {
            if (stopping || p != process) return;
            available = false;
            level = 0f;
            handle("N|");
            if (System.nanoTime() - startedNanos > 60_000_000_000L) restarts = 0;
            if (++restarts > 5) {
                GhostMod.LOGGER.warn("Media helper keeps closing, music info is off until restart");
                return;
            }
        }
        try {
            Thread.sleep(2000L << restarts);
        } catch (InterruptedException e) {
            return;
        }
        launch();
    }

    private synchronized void launch() {
        if (stopping) return;
        try (InputStream in = MediaBridge.class.getResourceAsStream("/assets/ghostvisuals/media.ps1")) {
            if (in == null) return;
            String script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));

            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-EncodedCommand", encoded);
            process = pb.start();
            stdin = process.getOutputStream();
            available = true;

            Process p = process;
            long now = System.nanoTime();
            Thread reader = new Thread(() -> {
                readLoop(p);
                ended(p, now);
            }, "ghostvisuals-media");
            reader.setDaemon(true);
            reader.start();
            Thread drain = new Thread(() -> {
                try (InputStream err = p.getErrorStream()) {
                    err.transferTo(OutputStream.nullOutputStream());
                } catch (IOException ignored) {
                }
            }, "ghostvisuals-media-err");
            drain.setDaemon(true);
            drain.start();
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Media bridge unavailable: {}", e.toString());
            available = false;
        }
    }

    public synchronized void stop() {
        stopping = true;
        if (process == null) return;
        try {
            send("quit");
        } catch (Exception ignored) {
        }
        process.destroy();
        process = null;
        available = false;
    }

    private void readLoop(Process process) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                handle(line);
            }
        } catch (IOException ignored) {
        }
    }

    private long pendingUntil;
    private void playback(boolean next) {
        long now = System.nanoTime();
        if (next != playing && pendingUntil != 0 && now < pendingUntil) return;
        pendingUntil = 0;
        if (next == playing) return;
        position = position();
        positionNanos = now;
        playing = next;
    }

    private synchronized void handle(String line) {
        try {
            if (line.startsWith("L|")) {
                level = Float.parseFloat(line.substring(2));
            } else if (line.startsWith("S|")) {
                playback("Playing".equalsIgnoreCase(line.substring(2).trim()));
            } else if (line.startsWith("M|")) {
                String[] p = line.split("\\|", -1);
                if (p.length >= 4) {
                    String name = decode(p[1]);
                    String by = decode(p[2]);
                    // drop the unread counter browsers put in front, e.g. "(9) "
                    name = name.replaceFirst("^\\(\\d+\\+?\\)\\s*", "");
                    tiktok = isTikTok(name, by);
                    title = tiktok ? "TikTok" : name;
                    artist = tiktok ? "" : by;
                    playback("Playing".equalsIgnoreCase(p[3].trim()));
                    hasSession = true;
                }
            } else if (line.startsWith("P|")) {
                String[] p = line.split("\\|", -1);
                if (pendingUntil != 0 && System.nanoTime() < pendingUntil) return;
                position = Float.parseFloat(p[1]);
                duration = Float.parseFloat(p[2]);
                positionNanos = System.nanoTime();
            } else if (line.startsWith("T|")) {
                String data = line.substring(2).trim();
                if (data.isEmpty()) {
                    pendingThumb = null;
                    thumbCleared = true;
                } else {
                    byte[] cover = Base64.getDecoder().decode(data);
                    thumbCleared = false; // the old "no cover" must not remove this one
                    pendingThumb = cover;
                }
            } else if (line.startsWith("N|")) {
                hasSession = false;
                pendingUntil = 0;
                title = "";
                artist = "";
                tiktok = false;
                playing = false;
                duration = 0f;
                pendingThumb = null;
                thumbCleared = true;
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isTikTok(String title, String artist) {
        if (!artist.isBlank() && !artist.equalsIgnoreCase("tiktok")) return false; // a song called TikTok
        String t = title.strip().toLowerCase(java.util.Locale.ROOT);
        return t.equals("tiktok") || t.startsWith("tiktok - ") || t.endsWith("| tiktok") || t.endsWith("on tiktok");
    }

    private static String decode(String b64) {
        if (b64.isEmpty()) return "";
        return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    // ── Commands ──────────────────────────────────────────────────────

    public void previous() {
        send("prev");
    }

    public synchronized void toggle() {
        if (hasSession && (stdin != null || linux != null)) {
            pendingUntil = 0;
            playback(!playing);
            pendingUntil = System.nanoTime() + 350_000_000L;
        }
        send("toggle");
    }

    public void next() {
        send("next");
    }

    private synchronized void send(String cmd) {
        if (linux != null) linux.send(cmd);
        if (stdin == null) return;
        try {
            stdin.write((cmd + "\n").getBytes(StandardCharsets.UTF_8));
            stdin.flush();
        } catch (IOException ignored) {
        }
    }

    // ── State ─────────────────────────────────────────────────────────

    public boolean isAvailable() {
        return available;
    }

    public boolean hasSession() {
        return available && hasSession && !title.isEmpty();
    }

    public boolean isPlaying() {
        return playing;
    }

    public String title() {
        return title;
    }

    public String artist() {
        return artist;
    }

    /** Master output peak, 0..1. Linux does not tell it without recording the sound, so there it is a calm beat. */
    public float level() {
        if (linux != null) {
            if (!playing) return 0f;
            double t = System.nanoTime() / 1e9;
            double beat = Math.pow(Math.abs(Math.sin(t * 5.6)), 3), sway = 0.5 + 0.5 * Math.sin(t * 2.3 + Math.sin(t * 0.7) * 2);
            return (float) (0.10 + 0.22 * beat + 0.16 * sway);
        }
        return level;
    }

    /** Track length in seconds, 0 when the player does not report it. */
    public float duration() {
        return duration;
    }

    public float position() {
        float p = position + (playing ? (System.nanoTime() - positionNanos) / 1e9f : 0f);
        return Math.max(0f, Math.min(duration, p));
    }

    /** A bright colour taken from the cover art (near white without one). */
    public int tint() {
        return tiktok ? 0xFFF6F6F6 : tint;
    }

    private static int tintOf(NativeImage image) {
        float r = 0f, g = 0f, b = 0f, total = 0f;
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                int c = image.getPixel(x * image.getWidth() / 12, y * image.getHeight() / 12);
                int cr = c >> 16 & 255, cg = c >> 8 & 255, cb = c & 255;
                // saturated pixels decide the colour, grey ones barely count
                float weight = 1f + Math.max(cr, Math.max(cg, cb)) - Math.min(cr, Math.min(cg, cb));
                r += cr * weight;
                g += cg * weight;
                b += cb * weight;
                total += weight;
            }
        }
        r /= total;
        g /= total;
        b /= total;
        float lift = 235f / Math.max(1f, Math.max(r, Math.max(g, b)));
        return 0xFF000000 | Math.min(255, (int) (r * lift)) << 16 | Math.min(255, (int) (g * lift)) << 8
                | Math.min(255, (int) (b * lift));
    }

    /** Uploads a freshly received cover image; call from the render thread. Returns the texture id or null. */
    public Identifier thumbnail() {
        byte[] bytes = pendingThumb;
        if (bytes != null) {
            pendingThumb = null;
            try {
                NativeImage image = NativeImage.read(bytes);
                tint = tintOf(image);
                Minecraft mc = Minecraft.getInstance();
                Identifier id = Identifier.fromNamespaceAndPath("ghostvisuals", "media/cover_" + (thumbCounter++));
                DynamicTexture texture = new DynamicTexture(() -> "ghostvisuals cover", image);
                mc.getTextureManager().register(id, texture);
                release();
                thumbId = id;
            } catch (Throwable t) {
                GhostMod.LOGGER.debug("Could not decode cover: {}", t.toString());
                // no cover is better than the one of the song before
                release();
                tint = 0xFFF6F6F6;
            }
        } else if (thumbCleared) {
            thumbCleared = false;
            release();
            tint = 0xFFF6F6F6;
        }
        return tiktok ? TIKTOK_COVER : thumbId;
    }

    private void release() {
        if (thumbId != null) {
            Minecraft.getInstance().getTextureManager().release(thumbId);
            thumbId = null;
        }
    }
}
