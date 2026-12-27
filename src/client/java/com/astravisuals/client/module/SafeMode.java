package com.astravisuals.client.module;

import com.astravisuals.AstraMod;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Safe mode: while it is on, risky modules ({@link Module#isRisky()}) cannot be enabled and are turned off.
 * It is always on after the game starts, and comes back on when you join a different server. Every risky module keeps its own record of being switched on;
 * the record cannot be cleared from the menu and lasts until the game is closed.
 */
public final class SafeMode {
    private static boolean on = true;
    private static boolean everOff;
    /** Where safe mode was last switched off or a server joined; null in the main menu. */
    private static String place;
    private static final Map<String, Use> used = new LinkedHashMap<>();

    /** How often a risky module was switched on in this session, and when last. */
    private record Use(int count, String time) {}

    private SafeMode() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("astravisuals").resolve("safemode.json");
    }

    /** Every new game start begins clean: safe mode on and no record of earlier sessions. */
    public static void load() {
        on = true;
        everOff = false;
        used.clear();
        try {
            Files.deleteIfExists(file());
        } catch (Exception e) {
            AstraMod.LOGGER.warn("Safe mode record not cleared", e);
        }
    }

    private static void save() {
        try {
            JsonObject o = new JsonObject();
            used.forEach((name, use) -> {
                JsonObject m = new JsonObject();
                m.addProperty("count", use.count);
                m.addProperty("last", use.time);
                o.add(name, m);
            });
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(o), StandardCharsets.UTF_8);
        } catch (Exception e) {
            AstraMod.LOGGER.warn("Safe mode record not saved", e);
        }
    }

    public static boolean isOn() {
        return on;
    }

    /** True if safe mode was turned off at least once in this game session. */
    public static boolean wasEverOff() {
        return everOff;
    }

    public static void turnOn() {
        on = true;
        for (Module m : ModuleManager.getInstance().getModules()) {
            if (m.isRisky() && m.isEnabled()) m.setEnabled(false);
        }
    }

    public static void turnOff() {
        if (!on) return;
        on = false;
        everOff = true;
        // switched off in the main menu: meant for the server joined next
        if (net.minecraft.client.Minecraft.getInstance().level == null) place = null;
    }

    /** A server allows what another one bans, so turning safe mode off counts for one server only. */
    public static void joined(String address) {
        String now = address == null ? "" : address.trim().toLowerCase(java.util.Locale.ROOT);
        boolean moved = place != null && !place.equals(now);
        place = now;
        if (on || !moved || now.isEmpty()) return;
        turnOn();
        com.astravisuals.client.hud.Notifications.info("Safe mode", "Safe mode is back on: new server");
    }

    /** Called when a risky module really switches on; a blocked attempt does not count. */
    static void record(Module module) {
        used.merge(module.getName(), new Use(1, LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))),
                (old, now) -> new Use(old.count + 1, now.time));
        save();
    }

    /** Line under the module's name, or null when it was not switched on in this session. */
    public static String usage(Module module) {
        Use use = used.get(module.getName());
        if (use == null) return null;
        if (module.isEnabled()) return "On since " + use.time + (use.count > 1 ? ", turned on " + use.count + "x" : "");
        return "Was on " + use.count + "x, last at " + use.time;
    }

    /** Short line for the menu under "Safe mode". */
    public static String hint() {
        return used.isEmpty() ? "No risky module used" : "Used: " + String.join(", ", used.keySet());
    }
}
