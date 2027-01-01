package com.ghostvisuals.client.discord;

import com.ghostvisuals.GhostMod;
import com.ghostvisuals.client.hud.MediaBridge;
import com.ghostvisuals.client.module.modules.player.NameChanger;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the Discord status says. The player writes the lines and can put words such as {server} in them.
 * It lives in config/ghostvisuals/rpc.json and not in a config, so it is never shared and a friend's config never changes it.
 */
public final class DiscordText {

    public static final int MAX = 100;
    /** The title and the two lines under it. */
    public static final String[] STANDARD = {"GhostVisuals", "Minecraft visuals", "{mode}"};
    /** Words that are replaced with what is going on in the game. */
    public static final String[] WORDS = {"server", "version", "mode", "players", "dimension", "item", "song", "nick"};

    /** What Discord gets; an empty line is not sent. */
    public record Shown(String name, String first, String second, boolean time, boolean button) {
    }

    private static final Pattern WORD = Pattern.compile("\\{([a-z]+)}");
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals").resolve("rpc.json");

    private static final String[] lines = STANDARD.clone();
    private static boolean time = true, button = true;
    private static String iconBase;

    static {
        load();
    }

    private DiscordText() {
    }

    public static String line(int i) {
        return lines[i];
    }

    public static boolean time() {
        return time;
    }

    public static boolean button() {
        return button;
    }

    /** Another folder with the icons, or null. */
    static String iconBase() {
        return iconBase;
    }

    private static JsonObject read() throws Exception {
        return Files.exists(FILE) ? JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
    }

    private static void load() {
        try {
            JsonObject o = read();
            if (o.has("iconBase")) iconBase = o.get("iconBase").getAsString().trim();
            String[] keys = {"title", "line1", "line2"};
            for (int i = 0; i < keys.length; i++) if (o.has(keys[i])) lines[i] = clean(o.get(keys[i]).getAsString());
            if (o.has("time")) time = o.get("time").getAsBoolean();
            if (o.has("button")) button = o.get("button").getAsBoolean();
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not read the Discord status text", e);
        }
    }

    public static void set(String title, String first, String second, boolean showTime, boolean showButton) {
        lines[0] = clean(title);
        lines[1] = clean(first);
        lines[2] = clean(second);
        time = showTime;
        button = showButton;
        JsonObject o;
        try {
            o = read();
        } catch (Exception e) {
            o = new JsonObject();
        }
        o.addProperty("title", lines[0]);
        o.addProperty("line1", lines[1]);
        o.addProperty("line2", lines[2]);
        o.addProperty("time", time);
        o.addProperty("button", button);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not save the Discord status text", e);
        }
    }

    private static String clean(String text) {
        String t = text.strip();
        return t.length() > MAX ? t.substring(0, MAX) : t;
    }

    static Shown current(Minecraft mc) {
        return fill(mc, lines[0], lines[1], lines[2], time, button);
    }

    /** Fills the words in. Also used for the preview, so it shows exactly what Discord gets. */
    public static Shown fill(Minecraft mc, String title, String first, String second, boolean time, boolean button) {
        String name = line(mc, clean(title)), a = line(mc, clean(first)), b = line(mc, clean(second));
        if (name.isEmpty()) name = STANDARD[0];
        // both lines can end up as "In the menu" or "Singleplayer"
        if (b.equals(a)) b = "";
        return new Shown(fit(name), fit(a), fit(b), time, button);
    }

    /** One line. A word without a value would leave half a sentence, so such a line says where you are or goes away. */
    private static String line(Minecraft mc, String template) {
        Matcher m = WORD.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String word = m.group(1), value = value(mc, word);
            if (value == null) {
                if (!java.util.Arrays.asList(WORDS).contains(word)) value = m.group();
                else if (word.equals("song") || word.equals("item") && mc.level != null) return "";
                else return mode(mc);
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        return m.appendTail(out).toString().strip();
    }

    private static String value(Minecraft mc, String word) {
        boolean in = mc.level != null && mc.player != null;
        return switch (word) {
            case "version" -> SharedConstants.getCurrentVersion().name();
            case "mode" -> mode(mc);
            case "nick" -> mc.getUser() == null ? null : NameChanger.apply(mc.getUser().getName());
            case "song" -> song();
            case "server" -> in ? server(mc) : null;
            case "players" -> in && mc.getConnection() != null ? String.valueOf(mc.getConnection().getOnlinePlayers().size()) : null;
            case "dimension" -> in ? dimension(mc) : null;
            case "item" -> !in || mc.player.getMainHandItem().isEmpty() ? null
                    : mc.player.getMainHandItem().getHoverName().getString().replaceAll("§.", "").strip();
            default -> null;
        };
    }

    private static String mode(Minecraft mc) {
        return mc.level == null ? "In the menu" : mc.hasSingleplayerServer() ? "Singleplayer" : "Multiplayer";
    }

    private static String dimension(Minecraft mc) {
        var d = mc.level.dimension();
        return d == Level.OVERWORLD ? "Overworld" : d == Level.NETHER ? "Nether" : d == Level.END ? "The End" : "Another world";
    }

    private static String song() {
        MediaBridge media = MediaBridge.get();
        media.start();
        if (!media.hasSession() || !media.isPlaying()) return null;
        return media.artist().isBlank() ? media.title() : media.artist() + " - " + media.title();
    }

    private static String server(Minecraft mc) {
        ServerData data = mc.getCurrentServer();
        if (mc.hasSingleplayerServer() || data == null) return null;
        return data.isRealm() ? "Realms" : address(data.ip);
    }

    /** The name of a server. Bare numbers are often somebody's home connection, so they never leave the computer. */
    static String address(String ip) {
        String host = ip.strip();
        int port = host.lastIndexOf(':');
        boolean six = port != host.indexOf(':');
        if (port >= 0 && !six) host = host.substring(0, port);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (six || !host.contains(".") || host.matches("[0-9.]+")) return "Private server";
        return host;
    }

    /** Discord takes 2 to 128 characters. */
    private static String fit(String text) {
        if (text.length() == 1) return text + "\u200b";
        return text.length() > 128 ? text.substring(0, 127) + "…" : text;
    }
}
