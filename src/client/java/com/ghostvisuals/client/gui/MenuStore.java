package com.ghostvisuals.client.gui;

import com.ghostvisuals.GhostMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * What the menus remember: how the pages are laid out, what is pinned and where the player was last. It holds
 * server addresses, so it lives in its own file and never becomes part of a config that can be shared.
 */
final class MenuStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int REMEMBERED = 200;

    private static final class Data {
        Map<String, Integer> layout = new LinkedHashMap<>();
        Map<String, Integer> sort = new LinkedHashMap<>();
        Set<String> pinned = new LinkedHashSet<>();
        Map<String, Long> joined = new LinkedHashMap<>();
        String lastName = "", lastAddress = "", ownBackground = "";
        boolean classicPause, welcomed;
    }

    private static Data data;

    private MenuStore() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals").resolve("menu.json");
    }

    private static Data data() {
        if (data != null) return data;
        try {
            if (Files.isRegularFile(file())) data = GSON.fromJson(Files.readString(file()), Data.class);
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not read the menu settings", e);
        }
        if (data == null) data = new Data();
        // a hand-edited file may miss parts
        if (data.layout == null) data.layout = new LinkedHashMap<>();
        if (data.sort == null) data.sort = new LinkedHashMap<>();
        if (data.pinned == null) data.pinned = new LinkedHashSet<>();
        if (data.joined == null) data.joined = new LinkedHashMap<>();
        if (data.lastName == null) data.lastName = "";
        if (data.lastAddress == null) data.lastAddress = "";
        if (data.ownBackground == null) data.ownBackground = "";
        return data;
    }

    private static void save() {
        try {
            Path file = file(), fresh = file.resolveSibling("menu.json.tmp");
            Files.createDirectories(file.getParent());
            Files.writeString(fresh, GSON.toJson(data()));
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not save the menu settings", e);
        }
    }

    static int layout(String page) {
        return value(data().layout, page);
    }

    static void layout(String page, int value) {
        data().layout.put(page, value);
        save();
    }

    static int sort(String page) {
        return value(data().sort, page);
    }

    static void sort(String page, int value) {
        data().sort.put(page, value);
        save();
    }

    private static int value(Map<String, Integer> map, String page) {
        Integer value = map.get(page);
        return value == null ? 0 : value;
    }

    static boolean pinned(String id) {
        return data().pinned.contains(id);
    }

    static void togglePin(String id) {
        if (!data().pinned.remove(id)) data().pinned.add(id);
        save();
    }

    /** Remembers a server the player just set off to. */
    static void joined(String name, String address) {
        Data d = data();
        d.lastName = name;
        d.lastAddress = address;
        d.joined.remove(address);
        d.joined.put(address, System.currentTimeMillis());
        while (d.joined.size() > REMEMBERED) d.joined.remove(d.joined.keySet().iterator().next());
        save();
    }

    /** @return when this address was last joined, 0 if never */
    static long joinedAt(String address) {
        Long at = data().joined.get(address);
        return at == null ? 0L : at;
    }

    /** The file name of the own picture behind the menus, "" for a built-in background. */
    static String ownBackground() {
        return data().ownBackground;
    }

    static void ownBackground(String name) {
        if (name.equals(data().ownBackground)) return;
        data().ownBackground = name;
        save();
    }

    /** True when the player went back to the game's own pause menu. */
    static boolean classicPause() {
        return data().classicPause;
    }

    static void classicPause(boolean value) {
        data().classicPause = value;
        save();
    }

    /** True once the first-start tips were read. */
    static boolean welcomed() {
        return data().welcomed;
    }

    static void welcome() {
        data().welcomed = true;
        save();
    }

    static String lastName() {
        return data().lastName;
    }

    static String lastAddress() {
        return data().lastAddress;
    }
}
