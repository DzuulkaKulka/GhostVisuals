package com.astravisuals.client.config;

import com.astravisuals.client.gui.MenuOptions;
import com.astravisuals.client.module.modules.visuals.GlassOptics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.astravisuals.AstraMod;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.setting.KeySetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import com.astravisuals.client.module.setting.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Named configs stored as JSON in {@code config/astravisuals/configs}.
 * A config holds the appearance and every module's enabled state, key and settings.
 */
public final class ConfigManager {

    public static final String DEFAULT = "default";
    public static final long AUTOSAVE_INTERVAL_MS = 5L * 60L * 1000L;

    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    private static String current = DEFAULT;
    private static boolean autoSave = true;
    private static long lastAutoCheck = System.currentTimeMillis();
    private static long lastSaved = 0L;
    private static boolean ready;

    private ConfigManager() {}

    // ── Paths ─────────────────────────────────────────────────────────

    private static Path root() {
        return FabricLoader.getInstance().getConfigDir().resolve("astravisuals");
    }

    private static Path dir() {
        return root().resolve("configs");
    }

    private static Path file(String name) {
        return dir().resolve(name + ".json");
    }

    private static Path stateFile() {
        return root().resolve("state.json");
    }

    // ── Lifecycle ─────────────────────────────────────────────────────

    /** Call once after modules are registered. Creates the default config and loads the active one. */
    public static void init() {
        try {
            Files.createDirectories(dir());
            com.astravisuals.client.module.SafeMode.load();
            if (!Files.exists(file(DEFAULT))) {
                write(DEFAULT, snapshot());
            }
            readState();
            if (!Files.exists(file(current))) current = DEFAULT;
            apply(read(current));
            ready = true;
            lastAutoCheck = System.currentTimeMillis();
            AstraMod.LOGGER.info("Loaded config '{}'", current);
        } catch (Exception e) {
            AstraMod.LOGGER.error("Config init failed", e);
        }
    }

    /** Runs every client tick; saves the active config every 5 minutes when it changed. */
    public static void tick() {
        if (!ready || !autoSave) return;
        long now = System.currentTimeMillis();
        if (now - lastAutoCheck < AUTOSAVE_INTERVAL_MS) return;
        lastAutoCheck = now;
        if (isDirty()) save();
    }

    public static void onShutdown() {
        if (ready && autoSave && isDirty()) save();
    }

    // ── Queries ───────────────────────────────────────────────────────

    public static String current() {
        return current;
    }

    public static boolean isAutoSave() {
        return autoSave;
    }

    public static void setAutoSave(boolean value) {
        autoSave = value;
        lastAutoCheck = System.currentTimeMillis();
        writeState();
    }

    public static long lastSavedMillis() {
        return lastSaved;
    }

    /** Milliseconds until the next autosave check. */
    public static long millisToAutoSave() {
        return Math.max(0L, AUTOSAVE_INTERVAL_MS - (System.currentTimeMillis() - lastAutoCheck));
    }

    public static long modified(String name) {
        try {
            return Files.getLastModifiedTime(file(name)).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    public static List<String> list() {
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir())) {
            stream.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(names::add);
        } catch (IOException ignored) {
        }
        names.remove(DEFAULT);
        names.add(0, DEFAULT);
        return names;
    }

    /** True when the active config on disk differs from the live state. */
    public static boolean isDirty() {
        try {
            JsonObject onDisk = read(current);
            return !snapshot().toString().equals(onDisk.toString());
        } catch (Exception e) {
            return true;
        }
    }

    // ── Actions ───────────────────────────────────────────────────────

    public static boolean save() {
        try {
            write(current, snapshot());
            lastSaved = System.currentTimeMillis();
            lastAutoCheck = lastSaved;
            return true;
        } catch (IOException e) {
            AstraMod.LOGGER.error("Could not save config {}", current, e);
            return false;
        }
    }

    /** Creates a config from the current state and makes it the active one. */
    public static String create(String rawName) {
        String name = sanitize(rawName);
        if (name.isEmpty()) return null;
        try {
            if (Files.exists(file(name))) return null;
            write(name, snapshot());
            current = name;
            writeState();
            lastAutoCheck = System.currentTimeMillis();
            return name;
        } catch (IOException e) {
            AstraMod.LOGGER.error("Could not create config {}", name, e);
            return null;
        }
    }

    public static boolean load(String name) {
        try {
            if (!Files.exists(file(name))) return false;
            apply(read(name));
            current = name;
            writeState();
            lastAutoCheck = System.currentTimeMillis();
            return true;
        } catch (Exception e) {
            AstraMod.LOGGER.error("Could not load config {}", name, e);
            return false;
        }
    }

    public static boolean delete(String name) {
        if (DEFAULT.equals(name)) return false;
        try {
            Files.deleteIfExists(file(name));
            if (name.equals(current)) load(DEFAULT);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** The config as JSON text: the live state for the active config, the saved file otherwise. */
    public static String exportText(String name) {
        try {
            if (name.equals(current)) return PRETTY.toJson(snapshot());
            return PRETTY.toJson(read(name));
        } catch (Exception e) {
            AstraMod.LOGGER.error("Could not export config {}", name, e);
            return null;
        }
    }

    /** Stores JSON text as a new config named after {@code base} (made unique) and loads it. Returns the name or null. */
    public static String importText(String base, String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return null;
            JsonObject obj = parsed.getAsJsonObject();
            if (!obj.has("modules") && !obj.has("appearance") && !obj.has("hud")) return null;
            String name = sanitize(base);
            if (name.isEmpty()) name = "Imported";
            String unique = name;
            for (int i = 2; Files.exists(file(unique)) || unique.equalsIgnoreCase(DEFAULT); i++) {
                String suffix = " " + i;
                unique = (name.length() + suffix.length() > 24 ? name.substring(0, 24 - suffix.length()) : name) + suffix;
            }
            write(unique, obj);
            if (!load(unique)) return null;
            save();
            return unique;
        } catch (Exception e) {
            AstraMod.LOGGER.error("Could not import config", e);
            return null;
        }
    }

    public static String sanitize(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceAll("[^A-Za-z0-9 _\\-]", "").replaceAll("\\s+", " ");
        if (s.length() > 24) s = s.substring(0, 24).trim();
        if (s.toLowerCase(Locale.ROOT).equals(DEFAULT)) return "";
        return s;
    }

    // ── Serialization ─────────────────────────────────────────────────

    private static JsonObject snapshot() {
        JsonObject root = new JsonObject();
        root.addProperty("format", 1);

        JsonObject appearance = new JsonObject();
        appearance.addProperty("accentHue", Math.round(Theme.getAccentHue() * 10f) / 10f);
        appearance.addProperty("blur", Theme.isBlur());
        appearance.addProperty("background", Theme.background());
        appearance.addProperty("animations", Theme.guiAnimations());
        appearance.addProperty("sounds", Theme.toggleSounds());
        appearance.addProperty("guiScale", Math.round(Theme.guiScale() * 100f) / 100f);
        appearance.addProperty("lyrics", Theme.lyrics());
        appearance.addProperty("discord", Theme.discordStatus());
        appearance.addProperty("mainMenu", MenuOptions.enabled());
        appearance.addProperty("menuBackground", MenuOptions.background().getIndex());
        JsonObject optics = new JsonObject();
        for (NumberSetting n : GlassOptics.current.controls) optics.addProperty(n.getName(), n.get());
        appearance.add("glass2", optics);
        root.add("appearance", appearance);

        JsonObject modules = new JsonObject();
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject m = new JsonObject();
            m.addProperty("enabled", module.isEnabled());
            m.addProperty("key", module.getKey());
            m.addProperty("bind", module.getBindMode().name());
            JsonObject settings = new JsonObject();
            for (Setting setting : module.getSettings()) {
                if (setting instanceof BooleanSetting b) {
                    settings.addProperty(setting.getName(), b.get());
                } else if (setting instanceof NumberSetting n) {
                    settings.addProperty(setting.getName(), n.get());
                } else if (setting instanceof ColorSetting c) {
                    settings.addProperty(setting.getName(), c.save());
                } else if (setting instanceof KeySetting k) {
                    settings.addProperty(setting.getName(), k.get());
                } else if (setting instanceof ModeSetting mode) {
                    settings.addProperty(setting.getName(), mode.getIndex());
                }
            }
            m.add("settings", settings);
            modules.add(module.getName(), m);
        }
        root.add("modules", modules);
        if (com.astravisuals.client.hud.HudManager.get() != null) {
            root.add("hud", com.astravisuals.client.hud.HudManager.get().saveLayout());
        }
        return root;
    }

    private static void apply(JsonObject root) {
        com.astravisuals.client.hud.Notifications.setSuppressed(true);
        try {
            applyInner(root);
        } finally {
            com.astravisuals.client.hud.Notifications.setSuppressed(false);
        }
    }

    private static void applyInner(JsonObject root) {
        if (root.has("appearance")) {
            JsonObject appearance = root.getAsJsonObject("appearance");
            if (appearance.has("accentHue")) Theme.setAccentHue(appearance.get("accentHue").getAsFloat());
            if (appearance.has("blur")) Theme.setBlur(appearance.get("blur").getAsBoolean());
            Theme.setBackground(appearance.has("background") ? appearance.get("background").getAsInt() : 2);
            JsonObject optics = appearance.getAsJsonObject("glass2");
            if (optics == null && root.has("modules")) {
                JsonObject old = root.getAsJsonObject("modules").getAsJsonObject("Liquid Glass 2.0");
                if (old != null) {
                    if (Theme.background() == 2 && (!old.has("enabled") || old.get("enabled").getAsBoolean()))
                        Theme.setBackground(3);
                    optics = old.getAsJsonObject("settings");
                }
            }
            GlassOptics.current.reset();
            if (optics != null) for (NumberSetting n : GlassOptics.current.controls) {
                JsonElement v = optics.get(n.getName());
                if (v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) n.set(v.getAsFloat());
            }
            if (appearance.has("animations")) Theme.setGuiAnimations(appearance.get("animations").getAsBoolean());
            if (appearance.has("sounds")) Theme.setToggleSounds(appearance.get("sounds").getAsBoolean());
            if (appearance.has("lyrics")) Theme.setLyrics(appearance.get("lyrics").getAsBoolean());
            if (appearance.has("discord")) Theme.setDiscordStatus(appearance.get("discord").getAsBoolean());
            if (appearance.has("guiScale")) Theme.setGuiScale(appearance.get("guiScale").getAsFloat());
            // the main menu used to be a module: keep what older configs chose
            JsonObject oldModules = root.getAsJsonObject("modules");
            JsonObject oldMenu = oldModules == null ? null : oldModules.getAsJsonObject("MainMenu");
            if (appearance.has("mainMenu")) MenuOptions.setEnabled(appearance.get("mainMenu").getAsBoolean());
            else if (oldMenu != null && oldMenu.has("enabled")) MenuOptions.setEnabled(oldMenu.get("enabled").getAsBoolean());
            if (appearance.has("menuBackground")) MenuOptions.background().setIndex(appearance.get("menuBackground").getAsInt());
            else if (oldMenu != null && oldMenu.has("settings") && oldMenu.getAsJsonObject("settings").has("Background"))
                MenuOptions.background().setIndex(oldMenu.getAsJsonObject("settings").get("Background").getAsInt());
        }

        if (root.has("hud") && com.astravisuals.client.hud.HudManager.get() != null) {
            com.astravisuals.client.hud.HudManager.get().loadLayout(root.getAsJsonObject("hud"));
        }

        if (!root.has("modules")) return;
        JsonObject modules = root.getAsJsonObject("modules");
        for (Module module : ModuleManager.getInstance().getModules()) {
            String key = module.getName();
            // "Sky" was renamed to "Ambience": old configs keep working
            if (!modules.has(key) && key.equals("Ambience") && modules.has("Sky")) key = "Sky";
            // "Butterfly Knife" became "Nóż", which also has the karambit
            boolean oldKnife = !modules.has(key) && key.equals("Nóż") && modules.has("Butterfly Knife");
            if (oldKnife) key = "Butterfly Knife";
            if (!modules.has(key)) continue;
            JsonObject m = modules.getAsJsonObject(key);
            try {
                if (m.has("key")) module.setKey(m.get("key").getAsInt());
                if (m.has("bind")) module.setBindMode(Module.BindMode.valueOf(m.get("bind").getAsString()));
                if (m.has("settings")) {
                    JsonObject settings = m.getAsJsonObject("settings");
                    for (Setting setting : module.getSettings()) {
                        if (!settings.has(setting.getName())) continue;
                        JsonElement v = settings.get(setting.getName());
                        if (setting instanceof BooleanSetting b) b.set(v.getAsBoolean());
                        else if (setting instanceof NumberSetting n) n.set(v.getAsFloat());
                        else if (setting instanceof KeySetting k) k.set(v.getAsInt());
                        else if (setting instanceof ColorSetting c) c.load(v.getAsString());
                        else if (setting instanceof ModeSetting mode) mode.setIndex(v.getAsInt());
                    }
                }
                if (oldKnife && module instanceof com.astravisuals.client.module.modules.visuals.KnifeModule knife) knife.migrateButterflyConfig();
                if (m.has("enabled") && module.isSaved()) module.setEnabled(m.get("enabled").getAsBoolean());
            } catch (Exception e) {
                AstraMod.LOGGER.warn("Could not apply config for module {}", module.getName(), e);
            }
        }
    }

    // ── IO ────────────────────────────────────────────────────────────

    private static JsonObject read(String name) throws IOException {
        String text = Files.readString(file(name), StandardCharsets.UTF_8);
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static void write(String name, JsonObject json) throws IOException {
        Files.createDirectories(dir());
        writeJson(file(name), json);
    }

    private static void writeJson(Path target, JsonObject data) throws IOException {
        Path tmp = Files.createTempFile(target.getParent(), "ghost-", ".tmp");
        try {
            Files.writeString(tmp, PRETTY.toJson(data), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void readState() {
        try {
            if (!Files.exists(stateFile())) return;
            JsonObject s = JsonParser.parseString(Files.readString(stateFile(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (s.has("current")) {
                String candidate = s.get("current").getAsString();
                if (!candidate.isBlank() && candidate.equals(sanitize(candidate))) current = candidate;
            }
            if (s.has("autoSave")) autoSave = s.get("autoSave").getAsBoolean();
        } catch (Exception ignored) {
        }
    }

    private static void writeState() {
        try {
            Files.createDirectories(root());
            JsonObject s = new JsonObject();
            s.addProperty("current", current);
            s.addProperty("autoSave", autoSave);
            writeJson(stateFile(), s);
        } catch (IOException ignored) {
        }
    }
}
