package com.ghostvisuals.client.cosmetics;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.GhostMod;
import com.ghostvisuals.client.mixin.SkinProcessInvoker;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
//#if 26.2 1.21.11
import net.minecraft.core.ClientAsset;
//#endif
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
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
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Client-side only skin and cape for the local player: nobody else sees them.
 * The choice lives in its own file (never in shareable configs), downloads run off the game thread.
 */
public final class Cosmetics {

    public record Preset(String id, String name, String hash) {}

    /** Official capes, loaded at runtime from Mojang's texture server. */
    public static final List<Preset> PRESETS = List.of(
            new Preset("minecon_2011", "MineCon 2011", "953cac8b779fe41383e675ee2b86071a71658f2180f56fbce8aa315ea70e2ed6"),
            new Preset("minecon_2012", "MineCon 2012", "a2e8d97ec79100e90a75d369d1b3ba81273c4f82bc1b737e934eed4a854be1b6"),
            new Preset("minecon_2013", "MineCon 2013", "153b1a0dfcbae953cdeb6f2c2bf6bf79943239b1372780da44bcbb29273131da"),
            new Preset("minecon_2015", "MineCon 2015", "b0cc08840700447322d953a02b965f1d65a13a603bf64b17c803c21446fe1635"),
            new Preset("minecon_2016", "MineCon 2016", "e7dfea16dc83c97df01a12fabbd1216359c0cd0ea42f9999b6e97c584963e980"),
            new Preset("migrator", "Migrator", "2340c0e03dd24a11b15a8b33c2a7e9e32abb2051b2481d0ba7defd635ca7a933"),
            new Preset("vanilla", "Vanilla", "f9a76537647989f9a0b6d001e320dac591c359e9e61a31f4ce11c88f207f0ad4"),
            new Preset("cherry", "Cherry Blossom", "afd553b39358a24edfe3b8a9a939fa5fa4faa4d9a9c3d6af8eafb377fa05c2bb"),
            new Preset("anniversary", "15th Anniversary", "cd9d82ab17fd92022dbd4a86cde4c382a7540e117fae7b9a2853658505a80625"),
            new Preset("founders", "Founder's", "99aba02ef05ec6aa4d42db8ee43796d6cd50e4b2954ab29f0caeb85f96bf52a1"),
            new Preset("purple_heart", "Purple Heart", "cb40a92e32b57fd732a00fc325e7afb00a7ca74936ad50d8e860152e482cfbde"),
            new Preset("followers", "Follower's", "569b7f2a1d00d26f30efe3f9ab9ac817b1e6d35f4f3cfb0324ef2d328223d350"),
            new Preset("mojang_studios", "Mojang Studios", "9e507afc56359978a3eb3e32367042b853cddd0995d17d0da995662913fb00f7"),
            new Preset("mojang_classic", "Mojang Classic", "5786fe99be377dfb6858859f926c4dbc995751e91cee373468c5fbf4865e7151"),
            new Preset("mojira", "Mojira Moderator", "ae677f7d98ac70a533713518416df4452fe5700365c09cf45d0d156ea9396551"),
            new Preset("translator", "Translator", "1bf91499701404e21bd46b0191d63239a4ef76ebde88d27e4d430ac211df681e"),
            new Preset("mapmaker", "Realms Mapmaker", "17912790ff164b93196f08ba71d0e62129304776d0f347334f8a6eae509f8a56"),
            new Preset("cobalt", "Cobalt", "ca35c56efe71ed290385f4ab5346a1826b546a54d519e6a3ff01efa01acce81"),
            new Preset("scrolls", "Scrolls", "3efadf6510961830f9fcc077f19b4daf286d502b5f5aafbd807c7bbffcaca245"),
            new Preset("prismarine", "Prismarine", "d8f8d13a1adf9636a16c31d47f3ecc9bb8d8533108aa5ad2a01b13b1a0c55eac"),
            new Preset("turtle", "Turtle", "5048ea61566353397247d2b7d946034de926b997d5e66c86483dfb1e031aee95"),
            new Preset("snowman", "Snowman", "23ec737f18bfe4b547c95935fc297dd767bb84ee55bfd855144d279ac9bfd9fe"),
            new Preset("spade", "Spade", "2e002d5e1758e79ba51d08d92a0f3a95119f2f435ae7704916507b6c565a7da8"),
            new Preset("millionth", "Millionth Customer", "70efffaf86fe5bc089608d3cb297d3e276b9eb7a8f9f2fe6659c23a2d8b18edf"));

    public static final String NO_CAPE = "none";
    private static final String PRESET = "preset:";
    private static final String DEFAULT = "default:";

    /** The skins every copy of the game has; the four at {@link #SLIM_FROM} and later have slim arms. */
    public static final List<String> DEFAULTS = List.of("Steve", "Ari", "Kai", "Sunny", "Zuri", "Alex", "Efe", "Makena", "Noor");
    private static final int SLIM_FROM = 5;

    /** Something chosen before: where it came from and what to call it. */
    public record Recent(String source, String name) {}
    /** A picture for the menu. */
    public record Look(Identifier id, boolean slim) {}
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int MAX_SIDE = 2048;

    private record Skin(Identifier id, boolean slim) {}
    private record Cape(Identifier id, boolean elytra) {}
    private record Pixels(BufferedImage image, boolean flag) {}

    private static final ExecutorService IO = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "ghostvisuals-cosmetics");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();

    private static boolean loaded, read, standalone;
    private static String skinSource = "";
    private static String capeSource = "";
    /** What was really put on last; null until something loads. */
    private static String skinWorn, capeWorn;
    private static int model; // 0 auto, 1 wide (Steve), 2 slim (Alex)
    private static volatile Skin skin;
    private static volatile Cape cape;
    private static volatile int skinRequest, capeRequest;
    private static String back = "";
    private static volatile String status = "";
    private static volatile boolean statusError;
    private static volatile long statusNanos;
    private static final List<Recent> recentSkins = new ArrayList<>(), recentCapes = new ArrayList<>();
    private static final Map<String, Look> looks = new HashMap<>();
    private static final java.util.Set<String> lookPending = new java.util.HashSet<>();
    private static PlayerSkin own, applied;
    private static int textureCounter;
    private static final Map<String, Cape> presetCapes = new HashMap<>();
    private static final java.util.Set<String> presetPending = new java.util.HashSet<>();
    private static final java.util.Map<String, Long> presetRetry = new java.util.HashMap<>();

    private Cosmetics() {}

    /** What happened last, for a few seconds after a choice; errors stay longer. Empty when there is nothing new. */
    public static String status() {
        return statusNanos != 0L && System.nanoTime() - statusNanos < (statusError ? 12_000_000_000L : 4_000_000_000L) ? status : "";
    }

    public static boolean statusError() { return statusError; }

    /** Forgets the last message. */
    public static void quiet() { statusNanos = 0L; }

    public static void say(String text, boolean error) {
        status = text;
        statusError = error;
        statusNanos = System.nanoTime();
    }

    public static List<Recent> recent(boolean cape) { ensureLoaded(); return cape ? recentCapes : recentSkins; }
    public static String skinSource() { ensureLoaded(); return skinSource; }
    public static String capeSource() { ensureLoaded(); return capeSource; }
    /** What is worn on the back, by its name in the files; empty for nothing. */
    public static String back() { read(); return back; }

    public static void setBack(String name) {
        ensureLoaded();
        back = name;
        persist();
    }

    public static int model() { ensureLoaded(); return model; }
    public static boolean isSelected(Preset preset) { return capeSource().equals(PRESET + preset.id()); }

    // ── applying ──────────────────────────────────────────────────────

    /**
     * The skin and the cape used to need a module that could be off. When it was off, nothing may appear
     * by itself after the update: the choice moves to the list of things used before.
     */
    public static void moveFromModule(boolean moduleWasOn) {
        read();
        if (standalone) return;
        standalone = true;
        if (!moduleWasOn) {
            remember(false, skinSource, null);
            remember(true, capeSource, null);
            skinSource = capeSource = "";
            model = 0;
        }
        persist();
    }

    private static Identifier defaultTexture(String name, boolean slim) {
        return Identifier.withDefaultNamespace("textures/entity/player/" + (slim ? "slim/" : "wide/") + name.toLowerCase(java.util.Locale.ROOT) + ".png");
    }

    public static Look defaultLook(String name) {
        boolean slim = DEFAULTS.indexOf(name) >= SLIM_FROM;
        return new Look(defaultTexture(name, slim), slim);
    }

    public static String defaultSource(String name) {
        return DEFAULT + name;
    }

    /** The player's real skin, or null as long as the game does not know it. */
    public static Look ownSkin() {
        PlayerSkin o = own;
        if (o == null) return null;
//#if 26.2 1.21.11
        return new Look(o.body().texturePath(), o.model() == PlayerModelType.SLIM);
//#else
//$         return new Look(o.texture(), o.model() == PlayerModelType.SLIM);
//#endif
    }

    /** The player's real cape, or null without one. */
    public static Look ownCape() {
        PlayerSkin o = own;
//#if 26.2 1.21.11
        return o == null || o.cape() == null ? null : new Look(o.cape().texturePath(), false);
//#else
//$         return o == null || o.capeTexture() == null ? null : new Look(o.capeTexture(), false);
//#endif
    }

    /** What the skin or the cape of now is called, or null when it is the player's own. */
    public static String worn(boolean cape) {
        String source = cape ? capeSource() : skinSource();
        if (source.isEmpty()) return null;
        if (cape && source.equals(NO_CAPE)) return Lang.t("No cape");
        if (!cape && source.startsWith(DEFAULT)) return source.substring(DEFAULT.length());
        for (Preset preset : PRESETS) if (cape && isSelected(preset)) return preset.name();
        for (Recent r : recent(cape)) if (r.source().equals(source)) return r.name();
        return source.startsWith(FILE) ? Lang.t("Own picture") : source;
    }

    /** The skin the local player should be drawn with. The player asks the player list, so the same skin comes by twice. */
    public static PlayerSkin apply(PlayerSkin original) {
        if (original == null || original == applied && applied != own) return original;
        own = original;
        return applied = dress(original);
    }

    private static PlayerSkin dress(PlayerSkin original) {
        ensureLoaded();
        Skin s = skin;
        Cape c = cape;
        boolean noCape = capeSource.equals(NO_CAPE);
        if (s == null && c == null && !noCape && model == 0) return original;

//#if 26.2 1.21.11
        PlayerModelType type = model == 1 ? PlayerModelType.WIDE : model == 2 ? PlayerModelType.SLIM
                : s == null ? original.model() : s.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE;
        ClientAsset.Texture body = s == null ? original.body() : asset(body(s, type));
        ClientAsset.Texture capeAsset = original.cape();
        ClientAsset.Texture elytra = original.elytra();
        if (noCape) {
            capeAsset = null;
            elytra = null;
        } else if (c != null) {
            capeAsset = asset(c.id());
            elytra = c.elytra() ? capeAsset : new ClientAsset.ResourceTexture(
                    Identifier.withDefaultNamespace("entity/equipment/wings/elytra"),
                    Identifier.withDefaultNamespace("textures/entity/equipment/wings/elytra.png"));
        }
        return new PlayerSkin(body, capeAsset, elytra, type, original.secure());
    }

    private static ClientAsset.Texture asset(Identifier id) {
        return new ClientAsset.ResourceTexture(id, id);
    }
//#else
//$         PlayerModelType type = model == 1 ? PlayerModelType.WIDE : model == 2 ? PlayerModelType.SLIM
//$                 : s == null ? original.model() : s.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE;
//$         Identifier body = s == null ? original.texture() : body(s, type);
//$         Identifier capeAsset = original.capeTexture();
//$         Identifier elytra = original.elytraTexture();
//$         if (noCape) {
//$             capeAsset = null;
//$             elytra = null;
//$         } else if (c != null) {
//$             capeAsset = c.id();
//$             elytra = c.elytra() ? capeAsset : Identifier.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");
//$         }
//$         return new PlayerSkin(body, s == null ? original.textureUrl() : null, capeAsset, elytra, type, original.secure());
//$     }
//#endif

    /** The skins of the game exist for both kinds of arms. */
    private static Identifier body(Skin s, PlayerModelType type) {
        return skinSource.startsWith(DEFAULT) && !s.id().getNamespace().equals("ghostvisuals")
                ? defaultTexture(skinSource.substring(DEFAULT.length()), type == PlayerModelType.SLIM) : s.id();
    }

    /** The picture of something used before; null until it is read from the disk (or downloaded again). */
    public static Look look(boolean cape, String source) {
        String key = (cape ? "cape|" : "skin|") + source;
        Look known = looks.get(key);
        if (known != null) return known;
        if (lookPending.add(key)) {
            IO.execute(() -> {
                try {
                    BufferedImage image;
                    boolean slim = false;
                    if (cape) {
                        image = capePixels(decode(capeBytes(source, false))).image();
                    } else {
                        Pixels pixels = skinPixels(source, false);
                        image = pixels.image();
                        slim = pixels.flag();
                    }
                    boolean arms = slim;
                    Minecraft.getInstance().execute(() -> looks.put(key, new Look(register("look_" + (++textureCounter), image), arms)));
                } catch (Exception e) {
                    GhostMod.LOGGER.warn("No picture for {}: {}", key, e.getMessage());
                }
            });
        }
        return null;
    }

    /** The picture changed, for example because the player has a new skin. */
    private static void forgetLook(String key) {
        lookPending.remove(key);
        Look old = looks.remove(key);
        if (old != null) drop(old.id());
    }

    /** Thumbnail for a preset tile; starts the download the first time. */
    public static Identifier presetTexture(Preset preset) {
        Cape c = presetCapes.get(preset.id());
        if (c != null) return c.id();
        Long retry = presetRetry.get(preset.id());
        if (retry != null && System.nanoTime() - retry < 0) return null;
        if (presetPending.add(preset.id())) {
            IO.execute(() -> {
                try {
                    Pixels pixels = presetPixels(preset);
                    Minecraft.getInstance().execute(() -> presetCape(preset, pixels));
                } catch (Exception e) {
                    GhostMod.LOGGER.warn("Cape {} not loaded: {}", preset.name(), e.getMessage());
                    Minecraft.getInstance().execute(() -> {
                        presetRetry.put(preset.id(), System.nanoTime() + 30_000_000_000L);
                        presetPending.remove(preset.id());
                    });
                }
            });
        }
        return null;
    }

    private static Cape presetCape(Preset preset, Pixels pixels) {
        return presetCapes.computeIfAbsent(preset.id(),
                k -> new Cape(register("preset_" + preset.id(), pixels.image()), pixels.flag()));
    }

    private static Pixels presetPixels(Preset preset) throws Exception {
        Path file = cacheFile("preset|" + preset.hash());
        if (Files.exists(file)) {
            try {
                return capePixels(decode(Files.readAllBytes(file)));
            } catch (Exception damaged) {
                GhostMod.LOGGER.warn("Cached cape {} is damaged, downloading it again", preset.name());
            }
        }
        byte[] bytes = download("https://textures.minecraft.net/texture/" + preset.hash());
        Pixels pixels = capePixels(decode(bytes));
        save(file, bytes);
        return pixels;
    }

    // ── choosing ──────────────────────────────────────────────────────

    public static void setSkin(String source) {
        setSkin(source, null);
    }

    /** {@code name} is what the list of used skins shows; null for the name of the player. */
    public static void setSkin(String source, String name) {
        ensureLoaded();
        String before = skinSource;
        skinSource = source == null ? "" : source.trim();
        loadSkin(before, name);
    }

    public static void setCape(String source) {
        setCape(source, null);
    }

    public static void setCape(String source, String name) {
        ensureLoaded();
        String before = capeSource;
        capeSource = source == null ? "" : source.trim();
        loadCape(before, name);
    }

    private static final int RECENTS = 10;

    /** Puts something in front of the list; what is there already keeps its place, so nothing jumps under the mouse. */
    private static void remember(boolean cape, String source, String name) {
        if (source.isEmpty() || source.equals(NO_CAPE) || source.startsWith(PRESET) || source.startsWith(DEFAULT)) return;
        List<Recent> list = cape ? recentCapes : recentSkins;
        for (Recent r : list) if (r.source().equals(source)) return;
        list.add(0, new Recent(source, name != null ? name : source.startsWith(FILE) ? Lang.t("Own picture") : source));
        while (list.size() > RECENTS) forgetLook((cape ? "cape|" : "skin|") + list.remove(list.size() - 1).source());
    }

    public static void setCape(Preset preset) {
        setCape(PRESET + preset.id());
    }

    public static void cycleModel() {
        ensureLoaded();
        model = (model + 1) % 3;
        persist();
    }

    private static final String FILE = "file:";

    /** Keeps a copy of a picture dropped onto the window, so moving the original changes nothing. */
    public static String importFile(Path picture) throws IOException {
        if (Files.size(picture) > MAX_BYTES) throw new IOException(Lang.t("file over 4 MB"));
        byte[] bytes = Files.readAllBytes(picture);
        decode(bytes);
        try {
            Path copy = cacheFile("dropped|" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes)));
            Files.createDirectories(copy.getParent());
            Files.write(copy, bytes);
            return FILE + copy.getFileName();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(Lang.t("could not copy the file"));
        }
    }

    // ── loading ───────────────────────────────────────────────────────

    public static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        read();
        loadSkin(null, null);
        loadCape(null, null);
        quiet();
    }

    private static void readRecents(JsonObject o, String key, List<Recent> into) {
        if (!o.has(key)) return;
        for (JsonElement e : o.getAsJsonArray(key)) {
            JsonObject r = e.getAsJsonObject();
            if (into.size() < RECENTS) into.add(new Recent(r.get("source").getAsString(), r.get("name").getAsString()));
        }
    }

    private static JsonArray writeRecents(List<Recent> list) {
        JsonArray out = new JsonArray();
        for (Recent r : list) {
            JsonObject o = new JsonObject();
            o.addProperty("source", r.source());
            o.addProperty("name", r.name());
            out.add(o);
        }
        return out;
    }

    private static void read() {
        if (read) return;
        read = true;
        try {
            if (Files.exists(stateFile())) {
                JsonObject o = JsonParser.parseString(Files.readString(stateFile(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (o.has("skin")) skinSource = o.get("skin").getAsString();
                if (o.has("cape")) capeSource = o.get("cape").getAsString();
                if (o.has("back")) back = o.get("back").getAsString();
                if (o.has("model")) model = Math.floorMod(o.get("model").getAsInt(), 3);
                standalone = o.has("standalone");
                readRecents(o, "recentSkins", recentSkins);
                readRecents(o, "recentCapes", recentCapes);
            }
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not read skin.json", e);
        }
    }

    /** The picture of a skin and whether its arms are slim; {@code fresh} asks Mojang again instead of using the kept copy. */
    private static Pixels skinPixels(String source, boolean fresh) throws Exception {
        Path file = cacheFile("skin|" + source);
        Path slimMark = file.resolveSibling(file.getFileName() + ".slim");
        boolean kept = Files.exists(file) && Files.exists(slimMark);
        if (fresh || !kept) {
            try {
                Fetched fetched = fetch(source, "SKIN");
                BufferedImage image = skinImage(decode(fetched.bytes()), source);
                boolean slim = fetched.slim() != null ? fetched.slim() : (image.getRGB(54, 20) >>> 24) == 0;
                save(file, png(image));
                save(slimMark, new byte[]{(byte) (slim ? 1 : 0)});
                return new Pixels(image, slim);
            } catch (Exception offline) {
                if (!kept) throw offline;
            }
        }
        return new Pixels(decode(Files.readAllBytes(file)), Files.readAllBytes(slimMark)[0] == 1);
    }

    private static byte[] capeBytes(String source, boolean fresh) throws Exception {
        Path file = cacheFile("cape|" + source);
        if (fresh || !Files.exists(file)) {
            try {
                return fetch(source, "CAPE").bytes();
            } catch (Exception offline) {
                if (!Files.exists(file)) throw offline;
            }
        }
        return Files.readAllBytes(file);
    }

    /** A choice that did not work leaves everything as it was; {@code before} is null when the game starts. */
    private static void loadSkin(String before, String name) {
        int request = ++skinRequest;
        String source = skinSource;
        if (source.isEmpty()) {
            drop(skin == null ? null : skin.id());
            skin = null;
            skinWorn = source;
            if (before != null) persist();
            say(Lang.t("Using your own skin"), false);
            return;
        }
        if (source.startsWith(DEFAULT)) {
            String who = source.substring(DEFAULT.length());
            Look look = defaultLook(DEFAULTS.contains(who) ? who : "Steve");
            drop(skin == null ? null : skin.id());
            skin = new Skin(look.id(), look.slim());
            skinWorn = source;
            if (before != null) persist();
            say(Lang.t("Skin set"), false);
            return;
        }
        say(Lang.t("Loading skin..."), false);
        IO.execute(() -> {
            try {
                Pixels pixels = skinPixels(source, true);
                Minecraft.getInstance().execute(() -> {
                    if (request != skinRequest) return;
                    Identifier old = skin == null ? null : skin.id();
                    skin = new Skin(register("skin_" + (++textureCounter), pixels.image()), pixels.flag());
                    skinWorn = source;
                    drop(old);
                    forgetLook("skin|" + source);
                    remember(false, source, name);
                    persist();
                    if (before != null) say(Lang.t("Skin set"), false);
                });
            } catch (Exception e) {
                fail("Skin", source, e);
                Minecraft.getInstance().execute(() -> {
                    if (request == skinRequest && before != null) skinSource = skinWorn != null ? skinWorn : before;
                });
            }
        });
    }

    private static void loadCape(String before, String name) {
        int request = ++capeRequest;
        String source = capeSource;
        if (source.isEmpty() || source.equals(NO_CAPE)) {
            replaceCape(null);
            capeWorn = source;
            if (before != null) persist();
            say(source.isEmpty() ? Lang.t("Using your own cape") : Lang.t("Cape hidden"), false);
            return;
        }
        say(Lang.t("Loading cape..."), false);
        IO.execute(() -> {
            try {
                if (source.startsWith(PRESET)) {
                    Preset preset = PRESETS.stream().filter(p -> (PRESET + p.id()).equals(source)).findFirst()
                            .orElseThrow(() -> new IOException(Lang.t("unknown cape")));
                    Pixels pixels = presetPixels(preset);
                    Minecraft.getInstance().execute(() -> {
                        if (request != capeRequest) return;
                        replaceCape(presetCape(preset, pixels));
                        capeWorn = source;
                        if (before != null) {
                            persist();
                            say(preset.name() + Lang.t(" cape set"), false);
                        }
                    });
                    return;
                }
                byte[] bytes = capeBytes(source, true);
                Pixels pixels = capePixels(decode(bytes));
                save(cacheFile("cape|" + source), bytes);
                Minecraft.getInstance().execute(() -> {
                    if (request != capeRequest) return;
                    replaceCape(new Cape(register("cape_" + (++textureCounter), pixels.image()), pixels.flag()));
                    capeWorn = source;
                    forgetLook("cape|" + source);
                    remember(true, source, name);
                    persist();
                    if (before != null) say(Lang.t("Cape set"), false);
                });
            } catch (Exception e) {
                fail("Cape", source, e);
                Minecraft.getInstance().execute(() -> {
                    if (request == capeRequest && before != null) capeSource = capeWorn != null ? capeWorn : before;
                });
            }
        });
    }

    private static void fail(String what, String source, Exception e) {
        GhostMod.LOGGER.warn("{} '{}' not loaded: {}", what, source, e.toString());
        say(Lang.t(what) + Lang.t(" failed: ") + (e instanceof IOException ? e.getMessage() : Lang.t("bad name or image")), true);
    }

    private static void replaceCape(Cape next) {
        Cape old = cape;
        cape = next;
        // preset textures stay registered for the tiles
        if (old != null && !presetCapes.containsValue(old)) drop(old.id());
    }

    private static Identifier register(String name, BufferedImage image) {
        NativeImage pixels = toNative(image);
        Identifier id = Identifier.fromNamespaceAndPath("ghostvisuals", "cosmetic/" + name);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "ghostvisuals " + name, pixels));
        return id;
    }

    private static void drop(Identifier id) {
        if (id != null && id.getNamespace().equals("ghostvisuals")) Minecraft.getInstance().getTextureManager().release(id);
    }

    // ── sources ───────────────────────────────────────────────────────

    private record Fetched(byte[] bytes, Boolean slim) {}

    /** A player name (looked up at Mojang) or a picture the player picked from disk. */
    private static Fetched fetch(String source, String kind) throws Exception {
        if (source.startsWith(FILE)) {
            String name = source.substring(FILE.length());
            if (!name.matches("[0-9a-f]+\\.png")) throw new IOException(Lang.t("unknown file"));
            return new Fetched(Files.readAllBytes(root().resolve("skins").resolve(name)), null);
        }
        if (source.matches("[A-Za-z0-9_]{1,16}")) {
            JsonObject profile = json("https://api.mojang.com/users/profiles/minecraft/" + source, Lang.t("no player ") + source);
            JsonObject session = json("https://sessionserver.mojang.com/session/minecraft/profile/"
                    + profile.get("id").getAsString(), Lang.t("no player ") + source);
            String value = session.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
            JsonObject textures = JsonParser.parseString(new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("textures");
            if (!textures.has(kind)) {
                throw new IOException(source + Lang.t(kind.equals("CAPE") ? " has no cape" : " has no custom skin"));
            }
            JsonObject texture = textures.getAsJsonObject(kind);
            boolean slim = texture.has("metadata") && texture.getAsJsonObject("metadata").has("model")
                    && texture.getAsJsonObject("metadata").get("model").getAsString().equals("slim");
            String url = texture.get("url").getAsString().replace("http://", "https://");
            return new Fetched(download(url), slim);
        }
        throw new IOException(Lang.t("type a player name"));
    }

    private static JsonObject json(String url, String error) throws Exception {
        try {
            return JsonParser.parseString(new String(download(url), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | IllegalStateException e) {
            throw new IOException(error);
        }
    }

    private static byte[] download(String url) throws Exception {
        URI uri = URI.create(url.replace(" ", "%20"));
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
            throw new IOException(Lang.t("only web links work"));
        }
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "GhostVisuals").GET().build();
        HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) throw new IOException(Lang.t("server said ") + response.statusCode());
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException(Lang.t("file over 4 MB"));
            return bytes;
        }
    }

    // ── images ────────────────────────────────────────────────────────

    private static BufferedImage decode(byte[] bytes) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException(Lang.t("not a PNG/JPG image"));
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) throw new IOException(Lang.t("image too big"));
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static NativeImage toNative(BufferedImage image) {
        NativeImage pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) pixels.setPixel(x, y, image.getRGB(x, y));
        }
        return pixels;
    }

    private static BufferedImage fromNative(NativeImage pixels) {
        BufferedImage image = new BufferedImage(pixels.getWidth(), pixels.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < pixels.getHeight(); y++) {
            for (int x = 0; x < pixels.getWidth(); x++) image.setRGB(x, y, pixels.getPixel(x, y));
        }
        return image;
    }

    /** Scales HD skins to 64 wide, then runs the game's own cleanup (which also converts old 64x32 skins). */
    private static BufferedImage skinImage(BufferedImage source, String name) throws IOException {
        int w = source.getWidth(), h = source.getHeight();
        if (w % 64 != 0 || (h != w && h * 2 != w)) throw new IOException(Lang.t("not a skin file (need 64x64)"));
        BufferedImage small = canvas(64, h == w ? 64 : 32);
        Graphics2D g = small.createGraphics();
        g.drawImage(source, 0, 0, small.getWidth(), small.getHeight(), null);
        g.dispose();
        try (NativeImage done = SkinProcessInvoker.ghostvisuals$process(toNative(small), name)) {
            return fromNative(done);
        }
    }

    /** Real cape files are used as they are; any other picture is painted onto the back of a cape. */
    private static Pixels capePixels(BufferedImage source) {
        int w = source.getWidth(), h = source.getHeight();
        BufferedImage out;
        if (w == h * 2 && w % 64 == 0) {
            out = canvas(w, h);
            paint(out, source, 0, 0, w, h);
        } else if ((w == 46 && h == 22) || (w == 22 && h == 17)) {
            out = canvas(64, 32);
            paint(out, source, 0, 0, w, h);
        } else {
            out = canvas(640, 320);
            // centre crop to the 10:16 shape of a cape
            int cw = w, ch = w * 16 / 10;
            if (ch > h) {
                ch = h;
                cw = Math.max(1, h * 10 / 16);
            }
            BufferedImage crop = source.getSubimage((w - cw) / 2, (h - ch) / 2, cw, Math.max(1, ch));
            Graphics2D g = out.createGraphics();
            g.setColor(new java.awt.Color(crop.getRGB(0, 0), false));
            g.fillRect(10, 0, 200, 10);
            g.fillRect(0, 10, 220, 160);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(crop, 10, 10, 100, 160, null);
            g.drawImage(crop, 120, 10, 100, 160, null);
            g.setColor(new java.awt.Color(0, 0, 0, 90));
            g.fillRect(120, 10, 100, 160);
            g.dispose();
        }
        return new Pixels(out, hasElytra(out));
    }

    private static boolean hasElytra(BufferedImage image) {
        int k = image.getWidth() / 64;
        for (int y = 2 * k; y < 22 * k; y++) {
            for (int x = 34 * k; x < 46 * k; x++) {
                if ((image.getRGB(x, y) >>> 24) != 0) return true;
            }
        }
        return false;
    }

    private static BufferedImage canvas(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static void paint(BufferedImage target, BufferedImage source, int x, int y, int w, int h) {
        Graphics2D g = target.createGraphics();
        g.drawImage(source, x, y, w, h, null);
        g.dispose();
    }

    // ── files ─────────────────────────────────────────────────────────

    private static Path root() {
        return FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals");
    }

    private static Path stateFile() {
        return root().resolve("skin.json");
    }

    private static Path cacheFile(String key) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-1").digest(key.getBytes(StandardCharsets.UTF_8));
        return root().resolve("skins").resolve(HexFormat.of().formatHex(hash) + ".png");
    }

    private static void save(Path file, byte[] bytes) {
        try {
            Files.createDirectories(file.getParent());
            // through a second file: a crash half way must not leave a broken one
            Path fresh = Files.createTempFile(file.getParent(), "ghost-", ".tmp");
            try {
                Files.write(fresh, bytes);
                Files.move(fresh, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(fresh);
            }
        } catch (IOException ignored) {
        }
    }

    private static void persist() {
        JsonObject o = new JsonObject();
        o.addProperty("skin", skinSource);
        o.addProperty("cape", capeSource);
        o.addProperty("back", back);
        o.addProperty("model", model);
        o.addProperty("standalone", true);
        o.add("recentSkins", writeRecents(recentSkins));
        o.add("recentCapes", writeRecents(recentCapes));
        save(stateFile(), o.toString().getBytes(StandardCharsets.UTF_8));
    }
}
