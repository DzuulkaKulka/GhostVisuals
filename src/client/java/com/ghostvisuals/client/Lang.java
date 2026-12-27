package com.ghostvisuals.client;

import com.ghostvisuals.GhostMod;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * The language of the mod's own screens: English unless the player picks Polish in Appearance.
 * It lives in its own file, so a config from a friend never changes it.
 *
 * <p>The code is written in English. {@link #t} looks a text up in {@code assets/ghostvisuals/ui/pl.json} when it is
 * drawn; a text that is not there stays English. Names saved in configs are never translated, only what is shown.
 */
public final class Lang {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals").resolve("language.txt");
    private static boolean polish = read();
    private static Map<String, String> words;

    private Lang() {}

    public static boolean polish() {
        return polish;
    }

    public static void setPolish(boolean value) {
        if (polish == value) return;
        polish = value;
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, value ? "pl" : "en");
        } catch (IOException e) {
            GhostMod.LOGGER.warn("Could not save the language", e);
        }
    }

    /** The text to show for an English one. */
    public static String t(String english) {
        if (!polish || english == null) return english;
        if (words == null) words = load();
        return words.getOrDefault(english, english);
    }

    /** Like {@link #t}, with values put in the places of %s. */
    public static String f(String english, Object... values) {
        return String.format(java.util.Locale.ROOT, t(english), values);
    }

    /** For the few texts that are written in both languages next to each other. */
    public static String tr(String pl, String en) {
        return polish ? pl : en;
    }

    private static boolean read() {
        try {
            return Files.exists(FILE) && Files.readString(FILE).trim().equals("pl");
        } catch (IOException e) {
            return false;
        }
    }

    private static Map<String, String> load() {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = Lang.class.getResourceAsStream("/assets/ghostvisuals/ui/pl.json")) {
            if (in != null) JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsString()));
        } catch (IOException | RuntimeException e) {
            GhostMod.LOGGER.warn("Could not read the Polish texts", e);
        }
        return map;
    }
}
