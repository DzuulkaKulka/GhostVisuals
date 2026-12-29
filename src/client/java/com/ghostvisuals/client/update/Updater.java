package com.ghostvisuals.client.update;

import com.ghostvisuals.GhostMod;
import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.Version;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Looks once per start whether the website has a newer version. Nothing is downloaded until the player agrees in
 * {@link com.ghostvisuals.client.gui.UpdateScreen}; the file is then checked and swapped in after the game closes.
 */
public final class Updater {
    public enum State { IDLE, DOWNLOADING, READY, FAILED }

    /** A newer version: its number, the file for this game with its size and SHA-256, and what changed. */
    public record Release(String version, String file, long size, String sha256, String[] title, List<String[]> changes) {
        public String heading() {
            return title[Lang.polish() ? 0 : 1];
        }

        public List<String> lines() {
            return changes.stream().map(c -> c[Lang.polish() ? 0 : 1]).toList();
        }
    }

    /** Another address only for tests on one computer, from the start command of the game. */
    private static final String SITE = System.getProperty("ghostvisuals.updates", "https://ghostvisuals.xyz/pobierz/");
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals");
    private static final Path OFF = DIR.resolve("updates.off");
    private static final long MOST = 150L << 20;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();

    private static boolean checked;
    private static volatile Release found;
    private static volatile State state = State.IDLE;
    private static volatile float progress;

    private Updater() {}

    public static boolean isOn() {
        return !Files.exists(OFF);
    }

    public static void setOn(boolean on) {
        try {
            Files.createDirectories(DIR);
            if (on) Files.deleteIfExists(OFF);
            else Files.writeString(OFF, "off");
        } catch (IOException e) {
            GhostMod.LOGGER.warn("Could not save the update switch", e);
        }
    }

    /** Asks the website for the newest version, once per start and never while the switch is off. */
    public static void check() {
        if (checked || !isOn()) return;
        checked = true;
        if (ownJar() == null) return;
        thread(() -> {
            try {
                Release r = parse(get(SITE + "latest.json"), game());
                if (newer(r.version, Version.get())) found = r;
            } catch (Exception e) {
                GhostMod.LOGGER.info("Could not check for a new version: {}", e.toString());
            }
        });
    }

    /** The newer version, or null when there is none (or no answer yet). */
    public static Release found() {
        return found;
    }

    public static State state() {
        return state;
    }

    /** How much of the file is here, 0 to 1. */
    public static float progress() {
        return progress;
    }

    /** Only after the player pressed Update. */
    public static void download() {
        Release r = found;
        if (r == null || state == State.DOWNLOADING || state == State.READY) return;
        state = State.DOWNLOADING;
        progress = 0f;
        thread(() -> {
            try {
                Path old = ownJar();
                Path file = old.resolveSibling(r.file + ".pending");
                if (!good(file, r)) fetch(r, file);
                swapOnExit(old, file, old.resolveSibling(r.file));
                state = State.READY;
            } catch (Exception e) {
                GhostMod.LOGGER.warn("Could not download the new version", e);
                state = State.FAILED;
            }
        });
    }

    private static void thread(Runnable work) {
        Thread t = new Thread(work, "GhostVisuals updates");
        t.setDaemon(true);
        t.start();
    }

    /** The file this mod was loaded from; null in a development run, where there is nothing to swap. */
    private static Path ownJar() {
        try {
            Path jar = FabricLoader.getInstance().getModContainer("ghostvisuals").orElseThrow().getOrigin().getPaths().getFirst()
                    .toAbsolutePath();
            return Files.isRegularFile(jar) && jar.toString().endsWith(".jar") ? jar : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String game() {
        return FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
    }

    // ── The website ───────────────────────────────────────────────────

    private static HttpRequest request(String url, int seconds) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(seconds))
                .header("User-Agent", "GhostVisuals/1.0").header("Cache-Control", "no-cache").GET().build();
    }

    private static String get(String url) throws Exception {
        HttpResponse<InputStream> answer = HTTP.send(request(url, 10), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = answer.body()) {
            if (answer.statusCode() != 200) throw new IOException("status " + answer.statusCode());
            return new String(in.readNBytes(1 << 16), StandardCharsets.UTF_8);
        }
    }

    /** Takes the file made for this game; the one for every game when the website has none of its own for it. */
    static Release parse(String json, String game) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        String version = o.get("version").getAsString(), file = "ghostvisuals-" + version + ".jar";
        JsonObject from = o;
        if (o.has("files") && o.getAsJsonObject("files").has(game) && game.matches("[0-9.]+")) {
            from = o.getAsJsonObject("files").getAsJsonObject(game);
            file = "ghostvisuals-" + version + "-mc" + game + ".jar";
        }
        String sha = from.get("sha256").getAsString();
        long size = from.get("size").getAsLong();
        if (!version.matches("\\d{1,3}(\\.\\d{1,3}){1,3}") || !sha.matches("[0-9a-f]{64}") || size <= 0 || size > MOST)
            throw new IllegalArgumentException("not a version file");
        List<String[]> changes = new ArrayList<>();
        for (var c : o.getAsJsonArray("changes")) changes.add(both(c.getAsJsonArray()));
        return new Release(version, file, size, sha, both(o.getAsJsonArray("title")), changes);
    }

    private static String[] both(JsonArray texts) {
        return new String[] {texts.get(0).getAsString(), texts.get(1).getAsString()};
    }

    /** 1.14.10 is newer than 1.14.9, and 1.15 than both. */
    static boolean newer(String site, String own) {
        if (!own.matches("\\d+(\\.\\d+)*")) return false;
        String[] a = site.split("\\."), b = own.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0, y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static void fetch(Release r, Path file) throws Exception {
        Path part = file.resolveSibling(file.getFileName() + ".part");
        try {
            // the address is always ours: nothing in the version file can point somewhere else
            HttpResponse<InputStream> answer = HTTP.send(request(SITE + r.file, 30),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = answer.body(); OutputStream out = Files.newOutputStream(part)) {
                if (answer.statusCode() != 200) throw new IOException("status " + answer.statusCode());
                byte[] block = new byte[1 << 16];
                long all = 0;
                for (int n; (n = in.read(block)) > 0; ) {
                    all += n;
                    if (all > r.size) throw new IOException("the file is bigger than announced");
                    out.write(block, 0, n);
                    progress = (float) all / r.size;
                }
            }
            if (!good(part, r)) throw new IOException("the file is damaged");
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    /** The whole file, unchanged, and really this mod in this version. */
    static boolean good(Path file, Release r) throws Exception {
        if (!Files.isRegularFile(file) || Files.size(file) != r.size) return false;
        MessageDigest sum = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] block = new byte[1 << 16];
            for (int n; (n = in.read(block)) > 0; ) sum.update(block, 0, n);
        }
        if (!HexFormat.of().formatHex(sum.digest()).equals(r.sha256)) return false;
        try (ZipFile zip = new ZipFile(file.toFile()); InputStream in = zip.getInputStream(zip.getEntry("fabric.mod.json"))) {
            JsonObject mod = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return mod.get("id").getAsString().equals("ghostvisuals") && mod.get("version").getAsString().equals(r.version);
        }
    }

    // ── The swap ──────────────────────────────────────────────────────

    /** Leaves a tiny helper behind when the game closes, however it closes. */
    private static void swapOnExit(Path old, Path file, Path fresh) throws IOException {
        Path home = DIR.resolve("update"), helper = home.resolve("com/ghostvisuals/client/update/Swap.class");
        Files.createDirectories(helper.getParent());
        try (InputStream in = Swap.class.getResourceAsStream("Swap.class")) {
            if (in == null) throw new IOException("no helper in the jar");
            Files.copy(in, helper, StandardCopyOption.REPLACE_EXISTING);
        }
        boolean windows = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win");
        Path bin = Path.of(System.getProperty("java.home"), "bin"), java = bin.resolve(windows ? "javaw.exe" : "java");
        if (!Files.exists(java)) java = bin.resolve(windows ? "java.exe" : "java");
        ProcessBuilder start = new ProcessBuilder(java.toString(), "-Xmx32m", "-cp", home.toAbsolutePath().toString(),
                Swap.class.getName(), Long.toString(ProcessHandle.current().pid()), old.toString(), file.toString(), fresh.toString())
                .directory(home.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                start.start();
            } catch (IOException e) {
                GhostMod.LOGGER.warn("Could not start the update helper", e);
            }
        }, "GhostVisuals update"));
    }
}
