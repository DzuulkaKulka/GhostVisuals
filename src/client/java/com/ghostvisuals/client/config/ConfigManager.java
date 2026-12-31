package com.ghostvisuals.client.config;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.MenuOptions;
import com.ghostvisuals.client.module.modules.visuals.GlassOptics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ghostvisuals.GhostMod;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.KeySetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.setting.Setting;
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
 * Named configs stored as JSON in {@code config/ghostvisuals/configs}.
 * A config holds the appearance and every module's enabled state, key and settings.
 */
public final class ConfigManager {

    public static final String DEFAULT = "default";
    public static final long AUTOSAVE_INTERVAL_MS = 5L * 60L * 1000L;

    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    private static String current = DEFAULT;
    private static boolean autoSave = true;
    private static long lastAutoCheck = System.currentTimeMillis();
    private static boolean ready;
    /** Everything as it is before any config is applied; fills in what a config does not mention. */
    private static JsonObject defaults = new JsonObject();
    private static String notice;
    /** The live state right after the active config was loaded or saved; null when its file needs writing again. */
    private static String baseline;

    private ConfigManager() {}

    // ── Paths ─────────────────────────────────────────────────────────

    private static Path root() {
        return FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals");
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
            defaults = snapshot();
            com.ghostvisuals.client.module.SafeMode.load();
            if (!Files.exists(file(DEFAULT))) {
                write(DEFAULT, snapshot());
            }
            readState();
            if (!Files.exists(file(current))) current = DEFAULT;
            JsonObject data = readOrBackup(current);
            if (data == null) {
                notice = Lang.t("Config was damaged, using defaults");
                data = defaults;
            }
            JsonObject oldSkins = object(object(data, "modules"), "SkinChanger");
            com.ghostvisuals.client.cosmetics.Cosmetics.moveFromModule(oldSkins != null && oldSkins.has("enabled") && oldSkins.get("enabled").getAsBoolean());
            apply(data);
            mark();
            ready = true;
            lastAutoCheck = System.currentTimeMillis();
            GhostMod.LOGGER.info("Loaded config '{}'", current);
        } catch (Exception e) {
            GhostMod.LOGGER.error("Config init failed", e);
            notice = Lang.t("Could not read your config");
        }
    }

    /** Runs every client tick; saves the active config every 5 minutes when it changed. */
    public static void tick() {
        if (notice != null && net.minecraft.client.Minecraft.getInstance().player != null) {
            com.ghostvisuals.client.hud.Notifications.info("Configs", notice);
            notice = null;
        }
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

    /** True when something changed since the active config was loaded or saved. */
    public static boolean isDirty() {
        return baseline == null || !snapshot().toString().equals(baseline);
    }

    /**
     * Remembers the live state as saved. Comparing with this instead of the file keeps configs from an older
     * version, which lack the newest settings, from showing up as changed when nothing was touched.
     */
    private static void mark() {
        try {
            read(current);
            baseline = snapshot().toString();
        } catch (Exception e) {
            baseline = null;
        }
    }

    // ── Actions ───────────────────────────────────────────────────────

    public static boolean save() {
        try {
            JsonObject now = snapshot();
            write(current, now);
            baseline = now.toString();
            lastAutoCheck = System.currentTimeMillis();
            return true;
        } catch (Exception e) {
            GhostMod.LOGGER.error("Could not save config {}", current, e);
            return false;
        }
    }

    /** Creates a config from the current state and makes it the active one. */
    public static String create(String rawName) {
        String name = sanitize(rawName);
        if (name.isEmpty()) return null;
        try {
            if (Files.exists(file(name))) return null;
            JsonObject now = snapshot();
            write(name, now);
            baseline = now.toString();
            current = name;
            writeState();
            lastAutoCheck = System.currentTimeMillis();
            return name;
        } catch (IOException e) {
            GhostMod.LOGGER.error("Could not create config {}", name, e);
            return null;
        }
    }

    /** Switches to another config. With auto save on, changes in the current one are saved first. */
    public static boolean load(String name) {
        if (!Files.exists(file(name))) return false;
        if (ready && autoSave && !name.equals(current) && isDirty() && !save()) return false;
        return switchTo(name);
    }

    private static boolean switchTo(String name) {
        try {
            JsonObject data = readOrBackup(name);
            if (data == null) return false;
            apply(data);
            current = name;
            mark();
            writeState();
            lastAutoCheck = System.currentTimeMillis();
            return true;
        } catch (Exception e) {
            GhostMod.LOGGER.error("Could not load config {}", name, e);
            return false;
        }
    }

    /** True when the name is taken by another config; the file system may ignore upper and lower case. */
    public static boolean exists(String name) {
        return Files.exists(file(name));
    }

    /** Gives a config a new name and returns it, or null when the name is empty, taken or the config is the default. */
    public static String rename(String name, String rawName) {
        String next = sanitize(rawName);
        if (DEFAULT.equals(name) || next.isEmpty() || !Files.exists(file(name))) return null;
        if (next.equals(name)) return name;
        if (Files.exists(file(next)) && !next.equalsIgnoreCase(name)) return null;
        try {
            // through a third name, because Windows ignores a move that only changes upper and lower case
            Path step = dir().resolve(next + ".renaming");
            Files.move(file(name), step, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.move(step, file(next));
            Files.deleteIfExists(backup(name));
        } catch (IOException e) {
            GhostMod.LOGGER.error("Could not rename config {}", name, e);
            if (!Files.exists(file(next))) return null;
        }
        if (name.equals(current)) {
            current = next;
            writeState();
        }
        return next;
    }

    public static boolean delete(String name) {
        if (DEFAULT.equals(name)) return false;
        try {
            Files.deleteIfExists(file(name));
            Files.deleteIfExists(backup(name));
            if (name.equals(current)) switchTo(DEFAULT);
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
            GhostMod.LOGGER.error("Could not export config {}", name, e);
            return null;
        }
    }

    /** The text for a friend: also carries the name, so the config is called the same on the other side. */
    public static String shareText(String name) {
        String text = exportText(name);
        if (text == null) return null;
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        dropPersonal(o);
        if (!DEFAULT.equals(name)) o.addProperty("name", name);
        return PRETTY.toJson(o);
    }

    /** What belongs to the player and not to the look of a config: it is never shared and never taken from a friend. */
    private static final String[] PERSONAL = {"animations", "sounds", "guiScale", "lyrics", "discord", "mainMenu",
            "menuBackground", "startPage", "bossBars"};

    private static void dropPersonal(JsonObject root) {
        JsonObject appearance = object(root, "appearance"), modules = object(root, "modules");
        if (appearance != null) for (String key : PERSONAL) appearance.remove(key);
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject m = savedModule(modules, module.getName()), settings = object(m, "settings");
            if (m == null) continue;
            m.remove("key");
            m.remove("bind");
            if (settings == null) continue;
            for (Setting setting : module.getSettings()) if (setting instanceof KeySetting) settings.remove(setting.getName());
        }
    }

    /** Puts the player's own keys and private options into a config from a friend. */
    private static void keepPersonal(JsonObject root) {
        JsonObject mine = snapshot();
        JsonObject appearance = child(root, "appearance"), myAppearance = object(mine, "appearance");
        for (String key : PERSONAL) appearance.add(key, myAppearance.get(key));
        JsonObject modules = child(root, "modules"), myModules = object(mine, "modules");
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject own = object(myModules, module.getName()), m = savedModule(modules, module.getName());
            if (m == null) m = child(modules, module.getName());
            m.add("key", own.get("key"));
            m.add("bind", own.get("bind"));
            JsonObject settings = null;
            for (Setting setting : module.getSettings()) {
                if (!(setting instanceof KeySetting key)) continue;
                if (settings == null) settings = child(m, "settings");
                settings.addProperty(setting.getName(), key.get());
            }
        }
    }

    private static JsonObject child(JsonObject parent, String key) {
        JsonObject o = object(parent, key);
        if (o == null) parent.add(key, o = new JsonObject());
        return o;
    }

    private static String sharedName(JsonObject o) {
        JsonElement e = o.remove("name");
        return e == null || !e.isJsonPrimitive() ? "" : sanitize(e.getAsString());
    }

    /**
     * Stores JSON text as a new config with the name its author gave it, or else named after {@code base} (made unique) and returns the name or null.
     * It is loaded too, unless that would throw away changes the player has not saved.
     */
    public static String importText(String base, String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return null;
            JsonObject obj = parsed.getAsJsonObject();
            if (!obj.has("modules") && !obj.has("appearance") && !obj.has("hud")) return null;
            String name = sharedName(obj);
            if (name.isEmpty()) name = sanitize(base);
            if (name.isEmpty()) name = "Imported";
            String unique = name;
            for (int i = 2; Files.exists(file(unique)) || unique.equalsIgnoreCase(DEFAULT); i++) {
                String suffix = " " + i;
                unique = (name.length() + suffix.length() > 24 ? name.substring(0, 24 - suffix.length()) : name) + suffix;
            }
            keepPersonal(obj);
            write(unique, obj);
            if (!autoSave && isDirty()) return unique;
            if (!load(unique)) {
                Files.deleteIfExists(file(unique));
                return null;
            }
            save();
            return unique;
        } catch (Exception e) {
            GhostMod.LOGGER.error("Could not import config", e);
            return null;
        }
    }

    public static String sanitize(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceAll("[^A-Za-z0-9 _\\-]", "").replaceAll("\\s+", " ");
        if (s.length() > 24) s = s.substring(0, 24).trim();
        // Windows keeps a few names for itself
        if (s.toLowerCase(Locale.ROOT).matches(DEFAULT + "|con|prn|aux|nul|(com|lpt)\\d")) return "";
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
        appearance.addProperty("bar", Theme.bar());
        appearance.addProperty("barNames", Theme.barNames());
        appearance.addProperty("columns", Theme.columns());
        appearance.addProperty("startPage", Theme.startPage());
        appearance.addProperty("corners", Theme.corners());
        appearance.addProperty("dim", Theme.dim());
        appearance.addProperty("bossBars", Theme.bossBars());
        JsonObject optics = new JsonObject();
        for (NumberSetting n : GlassOptics.current.controls) optics.addProperty(n.getName(), n.get());
        appearance.add("glass2", optics);
        root.add("appearance", appearance);

        JsonObject modules = new JsonObject();
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject m = new JsonObject();
            // on only while the key is down: saved as off, or it would stay on after a restart
            m.addProperty("enabled", module.isEnabled() && !com.ghostvisuals.client.module.ModuleKeys.holding(module));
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
                } else if (setting instanceof com.ghostvisuals.client.module.setting.ArtSetting art) {
                    settings.addProperty(setting.getName(), art.save());
                } else if (setting instanceof com.ghostvisuals.client.module.setting.HiddenSetting hidden) {
                    settings.addProperty(setting.getName(), hidden.save());
                }
            }
            m.add("settings", settings);
            modules.add(module.getName(), m);
        }
        root.add("modules", modules);
        if (com.ghostvisuals.client.hud.HudManager.get() != null) {
            root.add("hud", com.ghostvisuals.client.hud.HudManager.get().saveLayout());
        }
        return root;
    }

    private static void apply(JsonObject root) {
        com.ghostvisuals.client.hud.Notifications.setSuppressed(true);
        try {
            applyInner(root);
        } finally {
            com.ghostvisuals.client.hud.Notifications.setSuppressed(false);
        }
    }

    private static JsonObject object(JsonObject parent, String key) {
        JsonElement e = parent == null ? null : parent.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    /** Applies one value; a missing or broken one falls back to the default, so it cannot stop the rest. */
    private static void value(JsonObject from, JsonObject fallback, String key, java.util.function.Consumer<JsonElement> set) {
        for (JsonObject o : new JsonObject[]{from, fallback}) {
            JsonElement e = o == null ? null : o.get(key);
            if (e == null || e.isJsonNull()) continue;
            try {
                set.accept(e);
                return;
            } catch (RuntimeException broken) {
                GhostMod.LOGGER.warn("Ignored a broken value for {} in a config", key);
            }
        }
    }

    private static float number(JsonElement e) {
        float f = e.getAsFloat();
        if (!Float.isFinite(f)) throw new IllegalArgumentException("not a number");
        return f;
    }

    /** GLFW complains about codes it does not know on every check, so those become "no key". */
    private static int key(JsonElement e) {
        int k = e.getAsInt();
        return k >= org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE && k <= org.lwjgl.glfw.GLFW.GLFW_KEY_LAST ? k : org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN;
    }

    private static final String[][] OLD_KNIFE_SETTINGS = {{"Nóż", "Knife"}, {"Styl", "Style"}, {"Głośność", "Volume"},
            {"Oglądanie noża", "Inspect knife"}, {"Anuluj animację", "Cancel animation"},
            {"Zamknij / otwórz", "Close / open"}, {"Następny styl", "Next style"}};

    /** What a config says about a module, also under the names it had in older versions; null when nothing. */
    private static JsonObject savedModule(JsonObject modules, String name) {
        JsonObject m = object(modules, name);
        if (m != null) return m;
        return switch (name) {
            case "Ambience" -> object(modules, "Sky");
            case "Hats" -> object(modules, "ChinaHat");
            case "KnifeChanger" -> {
                // "Butterfly Knife" became "Nóż" (with the karambit), which became "KnifeChanger"
                JsonObject knife = object(modules, "Nóż");
                yield knife != null ? knife : object(modules, "Butterfly Knife");
            }
            default -> null;
        };
    }

    private static void applyInner(JsonObject root) {
        JsonObject modules = object(root, "modules");
        applyAppearance(root, modules);

        if (com.ghostvisuals.client.hud.HudManager.get() != null) {
            com.ghostvisuals.client.hud.HudManager.get().loadLayout(object(root, "hud"), object(defaults, "hud"));
        }

        for (Module module : ModuleManager.getInstance().getModules()) {
            String name = module.getName();
            JsonObject m = savedModule(modules, name);
            boolean oldKnife = m != null && name.equals("KnifeChanger") && m == object(modules, "Butterfly Knife");
            JsonObject def = object(object(defaults, "modules"), name);
            try {
                value(m, def, "key", v -> module.setKey(key(v)));
                value(m, def, "bind", v -> module.setBindMode(Module.BindMode.valueOf(v.getAsString())));
                JsonObject settings = object(m, "settings"), defSettings = object(def, "settings");
                // "Fog" (0 to 3) became "Fog amount" (percent)
                if (settings != null && name.equals("Ambience") && settings.has("Fog") && !settings.has("Fog amount"))
                    settings.addProperty("Fog amount", com.ghostvisuals.client.module.modules.visuals.Sky.fogAmount(number(settings.get("Fog"))));
                // Automatic fog used to take the colour of the sky. Dense fog now gets the client colour the menu showed for it.
                if (settings != null && name.equals("Ambience") && !settings.has("Fog matches sky"))
                    settings.addProperty("Fog matches sky", (!settings.has("Fog color") || settings.get("Fog color").getAsString().equals("auto"))
                            && (!settings.has("Fog amount") || number(settings.get("Fog amount")) <= 10f));
                // "Color fill" was a part of "Fill" before 1.16.6
                if (settings != null && module instanceof com.ghostvisuals.client.module.modules.visuals.Chams && settings.has("Fill") && !settings.has("Color fill"))
                    settings.addProperty("Color fill", com.ghostvisuals.client.module.modules.visuals.Chams.oldColorFill(number(settings.get("Fill"))));
                // these had Polish names before 1.14.2
                if (settings != null && name.equals("KnifeChanger")) {
                    for (String[] renamed : OLD_KNIFE_SETTINGS) {
                        if (settings.has(renamed[0]) && !settings.has(renamed[1])) settings.add(renamed[1], settings.get(renamed[0]));
                    }
                }
                for (Setting setting : module.getSettings()) {
                    value(settings, defSettings, setting.getName(), v -> {
                        if (setting instanceof BooleanSetting b) b.set(v.getAsBoolean());
                        else if (setting instanceof NumberSetting n) n.set(number(v));
                        else if (setting instanceof KeySetting k) k.set(key(v));
                        else if (setting instanceof ColorSetting c) c.load(v.getAsString());
                        else if (setting instanceof ModeSetting mode) mode.setIndex(v.getAsInt());
                        else if (setting instanceof com.ghostvisuals.client.module.setting.ArtSetting art) art.load(v.getAsString());
                        else if (setting instanceof com.ghostvisuals.client.module.setting.HiddenSetting hidden) hidden.load(v.getAsString());
                    });
                }
                if (oldKnife && module instanceof com.ghostvisuals.client.module.modules.visuals.KnifeModule knife) knife.migrateButterflyConfig();
                if (module.isSaved()) value(m, def, "enabled", v -> module.setEnabled(v.getAsBoolean()));
            } catch (Exception e) {
                GhostMod.LOGGER.warn("Could not apply config for module {}", module.getName(), e);
            }
        }
    }

    private static void applyAppearance(JsonObject root, JsonObject modules) {
        JsonObject def = object(defaults, "appearance"), saved = object(root, "appearance");
        JsonObject from = saved == null ? def : saved;
        if (from == null) return;
        value(from, def, "accentHue", v -> Theme.setAccentHue(number(v)));
        value(from, def, "blur", v -> Theme.setBlur(v.getAsBoolean()));
        Theme.setBackground(2); // configs from before this option used the third one
        value(from, null, "background", v -> Theme.setBackground(v.getAsInt()));
        JsonObject optics = object(from, "glass2");
        if (optics == null) {
            JsonObject old = object(modules, "Liquid Glass 2.0");
            if (old != null) optics = object(old, "settings");
        }
        GlassOptics.current.reset();
        for (NumberSetting n : GlassOptics.current.controls) value(optics, null, n.getName(), v -> n.set(number(v)));
        value(from, def, "animations", v -> Theme.setGuiAnimations(v.getAsBoolean()));
        value(from, def, "sounds", v -> Theme.setToggleSounds(v.getAsBoolean()));
        value(from, def, "lyrics", v -> Theme.setLyrics(v.getAsBoolean()));
        value(from, def, "discord", v -> Theme.setDiscordStatus(v.getAsBoolean()));
        value(from, def, "guiScale", v -> Theme.setGuiScale(number(v)));
        value(from, def, "bar", v -> Theme.setBar(v.getAsInt()));
        value(from, def, "barNames", v -> Theme.setBarNames(v.getAsBoolean()));
        value(from, def, "columns", v -> Theme.setColumns(v.getAsInt()));
        value(from, def, "startPage", v -> Theme.setStartPage(v.getAsInt()));
        value(from, def, "corners", v -> Theme.setCorners(v.getAsInt()));
        value(from, def, "dim", v -> Theme.setDim(v.getAsInt()));
        value(from, def, "bossBars", v -> Theme.setBossBars(v.getAsBoolean()));
        // the main menu used to be a module: keep what older configs chose
        JsonObject oldMenu = object(modules, "MainMenu"), oldMenuSettings = object(oldMenu, "settings");
        if (from.has("mainMenu") || oldMenu == null) value(from, def, "mainMenu", v -> MenuOptions.setEnabled(v.getAsBoolean()));
        else value(oldMenu, null, "enabled", v -> MenuOptions.setEnabled(v.getAsBoolean()));
        if (from.has("menuBackground") || oldMenuSettings == null)
            value(from, def, "menuBackground", v -> MenuOptions.background().setIndex(v.getAsInt()));
        else value(oldMenuSettings, null, "Background", v -> MenuOptions.background().setIndex(v.getAsInt()));
    }

    // ── IO ────────────────────────────────────────────────────────────

    private static JsonObject read(String name) throws IOException {
        String text = Files.readString(file(name), StandardCharsets.UTF_8);
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Path backup(String name) {
        return dir().resolve(name + ".json.bak");
    }

    /** The config, or its backup when the file is damaged; null when neither can be read. */
    private static JsonObject readOrBackup(String name) throws IOException {
        try {
            return read(name);
        } catch (com.google.gson.JsonParseException | IllegalStateException | java.nio.charset.CharacterCodingException e) {
            GhostMod.LOGGER.warn("Config {} is damaged", name, e);
        }
        Path copy = backup(name);
        if (!Files.exists(copy)) return null;
        try {
            JsonObject data = JsonParser.parseString(Files.readString(copy, StandardCharsets.UTF_8)).getAsJsonObject();
            notice = Lang.t("Restored ") + name + Lang.t(" from its backup");
            return data;
        } catch (com.google.gson.JsonParseException | IllegalStateException | java.nio.charset.CharacterCodingException e) {
            return null;
        }
    }

    private static void write(String name, JsonObject json) throws IOException {
        Files.createDirectories(dir());
        Path target = file(name);
        if (Files.exists(target)) {
            // keep the previous version; a damaged file is put aside and never replaces a good backup
            Path copy = backup(name);
            try {
                read(name);
            } catch (com.google.gson.JsonParseException | IllegalStateException | java.nio.charset.CharacterCodingException e) {
                copy = dir().resolve(name + ".json.broken");
            }
            Files.copy(target, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        writeJson(target, json);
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
