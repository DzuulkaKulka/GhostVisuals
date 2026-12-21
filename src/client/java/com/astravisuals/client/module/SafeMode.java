package com.astravisuals.client.module;

import com.astravisuals.AstraMod;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Safe mode: while it is on, risky modules ({@link Module#isRisky()}) cannot be enabled and are turned off.
 * It is always on after the game starts. Turning it off is remembered only until the game is closed.
 */
public final class SafeMode {
    private static boolean on = true;
    private static int offCount;
    private static String lastOff = "";

    private SafeMode() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("astravisuals").resolve("safemode.json");
    }

    /** Every new game start begins clean: safe mode on and no record of earlier sessions. */
    public static void load() {
        on = true;
        offCount = 0;
        lastOff = "";
        try {
            Files.deleteIfExists(file());
        } catch (Exception e) {
            AstraMod.LOGGER.warn("Safe mode record not cleared", e);
        }
    }

    private static void save() {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("offCount", offCount);
            o.addProperty("lastOff", lastOff);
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
        return offCount > 0;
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
        offCount++;
        lastOff = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        save();
    }

    /** Short line for the menu under "Safe mode". */
    public static String hint() {
        if (offCount == 0) return on ? "Never turned off" : "Off (first time)";
        return "Was off before: " + offCount + "x, " + lastOff.split(" ")[0];
    }
}
