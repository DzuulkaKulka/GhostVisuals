package com.ghostvisuals.client.sound;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.GhostMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.lwjgl.BufferUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The player's own .ogg sounds from links. Each file is kept on disk, so a link that expires later
 * (Discord does that) keeps working. The links stay out of shareable configs.
 */
public final class CustomSounds {

    public static final String[] KEYS = {"normal", "crit", "sweep", "kill"};
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SECONDS = 5;

    private static final String[] links = {"", "", "", ""};
    private static final Clip[] clips = new Clip[4];
    private static final String[] status = {"", "", "", ""};
    private static final int[] request = new int[4];
    private static boolean loaded;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ghostvisuals-sounds");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();

    private CustomSounds() {}

    public static String link(int slot) { ensureLoaded(); return links[slot]; }
    public static synchronized Clip clip(int slot) { ensureLoaded(); return clips[slot]; }
    public static synchronized String status(int slot) { return status[slot]; }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try {
            Path file = folder().resolve("hitsounds.json");
            if (!Files.exists(file)) return;
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            for (int i = 0; i < KEYS.length; i++) {
                if (json.has(KEYS[i])) fetch(i, json.get(KEYS[i]).getAsString(), false, null);
            }
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not read hit sound links: {}", e.toString());
        }
    }

    /** An empty link removes the custom sound. {@code done} runs off the game thread once it plays. */
    public static synchronized void set(int slot, String link, Runnable done) {
        ensureLoaded();
        fetch(slot, link, true, done);
    }

    private static synchronized void fetch(int slot, String raw, boolean save, Runnable done) {
        String link = raw.trim();
        int id = ++request[slot];
        if (link.isEmpty()) {
            links[slot] = "";
            clips[slot] = null;
            status[slot] = Lang.t("No custom sound");
            if (save) save();
            return;
        }
        status[slot] = Lang.t("Downloading...");
        links[slot] = link;
        IO.execute(() -> {
            try {
                Path cache = folder().resolve("sounds").resolve(sha1(link) + ".ogg");
                Clip clip = kept(cache);
                if (clip == null) {
                    byte[] bytes = download(link);
                    clip = decode(bytes);
                    keep(cache, bytes);
                }
                Clip ready = clip;
                synchronized (CustomSounds.class) {
                    if (id != request[slot]) return;
                    clips[slot] = ready;
                    status[slot] = Lang.t("Ready");
                    if (save) save();
                }
                if (done != null) done.run();
            } catch (Exception e) {
                synchronized (CustomSounds.class) {
                    if (id != request[slot]) return;
                    clips[slot] = null;
                    status[slot] = e.getMessage() == null ? Lang.t("Could not load that link") : e.getMessage();
                }
            }
        });
    }

    /** The sound downloaded before; null when there is none or its file is damaged, so it is downloaded again. */
    private static Clip kept(Path cache) {
        if (!Files.exists(cache)) return null;
        try {
            return decode(Files.readAllBytes(cache));
        } catch (Exception damaged) {
            return null;
        }
    }

    private static void keep(Path cache, byte[] bytes) throws IOException {
        Files.createDirectories(cache.getParent());
        Path fresh = Files.createTempFile(cache.getParent(), "ghost-", ".tmp");
        try {
            Files.write(fresh, bytes);
            Files.move(fresh, cache, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(fresh);
        }
    }

    private static byte[] download(String link) throws Exception {
        String url = link.replace(" ", "%20");
        // a GitHub page link points at a web page; the file itself is on the raw host
        url = url.replaceFirst("^https://github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/", "https://raw.githubusercontent.com/$1/$2/");
        URI uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
            throw new IOException(Lang.t("Only web links work"));
        }
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "GhostVisuals").GET().build();
        HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) throw new IOException(Lang.t("Server said ") + response.statusCode());
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException(Lang.t("File is over 2 MB"));
            return bytes;
        }
    }

    private static Clip decode(byte[] bytes) throws IOException {
        String head = new String(bytes, 0, Math.min(bytes.length, 128), StandardCharsets.ISO_8859_1);
        if (!head.startsWith("OggS")) throw new IOException(Lang.t("That is not an .ogg file"));
        if (head.contains("OpusHead")) throw new IOException(Lang.t("Opus .ogg does not work, use Vorbis"));
        try (JOrbisAudioStream stream = new JOrbisAudioStream(new ByteArrayInputStream(bytes))) {
            var format = stream.getFormat();
            int limit = (int) format.getSampleRate() * format.getChannels() * 2 * MAX_SECONDS;
            ByteBuffer all = stream.read(limit);
            ByteBuffer data = BufferUtils.createByteBuffer(Math.min(all.remaining(), limit));
            all.limit(all.position() + data.capacity());
            data.put(all).flip();
            return new Clip(data, format);
        }
    }

    private static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals");
    }

    private static void save() {
        try {
            JsonObject json = new JsonObject();
            for (int i = 0; i < KEYS.length; i++) json.addProperty(KEYS[i], links[i]);
            Files.createDirectories(folder());
            Files.writeString(folder().resolve("hitsounds.json"), json.toString());
        } catch (IOException e) {
            GhostMod.LOGGER.warn("Could not save hit sound links: {}", e.toString());
        }
    }

    private static String sha1(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
