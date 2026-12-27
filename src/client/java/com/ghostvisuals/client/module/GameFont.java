package com.ghostvisuals.client.module;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.module.setting.ActionSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.awt.Font;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;

public final class GameFont extends Module {
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals/fonts");
    private static GameFont instance;
    private final ModeSetting face = add(new ModeSetting("Typeface", new String[]{"Inter", "Jakarta", "Custom"}, 0));
    private volatile int applied = -1;
    private int pending = -1, delay;
    private CompletableFuture<?> reload;
    /** What the game is given: the font's description and its one file. */
    public record Sheet(byte[] json, byte[] data, String path) {}
    private static volatile Sheet current;
    private static volatile boolean primed;

    /** The first load of the game's resources already gets the font, so the game does not load twice. */
    public static Sheet sheet() {
        GameFont font = instance;
        if (!primed && font != null && font.isEnabled()) {
            primed = true;
            int choice = font.face.getIndex(), size = scale();
            try (InputStream input = open(choice)) {
                current = build(input, size);
                font.applied = choice * 100 + size;
            } catch (Exception | LinkageError ex) {
                com.ghostvisuals.GhostMod.LOGGER.warn("Cannot read game font yet", ex);
            }
        }
        primed = true;
        return current;
    }

    /** One font pixel per screen pixel: letters are drawn for the GUI scale in use. */
    private static int scale() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) return 4;
        return Math.max(2, Math.min(6, mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode())));
    }

    public GameFont() {
        super("Game Font", "Minecraft text. Custom takes a .ttf or .otf file from the font folder", Category.VISUALS);
        instance = this;
        try { Files.createDirectories(DIR); } catch (IOException ignored) {}
        add(new ActionSetting("Font folder", "Open", () -> {
            try { Files.createDirectories(DIR); } catch (IOException ignored) {}
            net.minecraft.util.Util.getPlatform().openPath(DIR);
        }));
        add(new ActionSetting("Custom font", "Reload", () -> {
            face.setIndex(2);
            applied = -2;
            setEnabled(true);
        }));
    }

    static void refresh() {
        if (instance != null) instance.update();
    }

    private void update() {
        if (reload != null && !reload.isDone()) return;
        int size = scale(), choice = isEnabled() ? face.getIndex() * 100 + size : -1;
        if (pending != choice) {
            // a window being resized or a list being clicked through: wait until it settles
            delay = choice < 0 ? 0 : pending >= 0 && pending / 100 == choice / 100 ? 20 : 7;
            pending = choice;
        }
        if (choice == applied || delay-- > 0) return;
        Sheet next = null;
        if (choice >= 0) {
            try (InputStream input = open(choice / 100)) {
                next = build(input, size);
            } catch (Exception ex) {
                com.ghostvisuals.GhostMod.LOGGER.warn("Cannot read game font, restoring Minecraft font", ex);
                setEnabled(false);
                choice = -1;
                var mc = Minecraft.getInstance();
                var warning = net.minecraft.network.chat.Component.literal(
                        Lang.t("GhostVisuals: no working .ttf or .otf file in config/ghostvisuals/fonts"));
                //#if 26.2
                if (mc.player != null) mc.player.sendSystemMessage(warning);
                //#else
                //$ if (mc.player != null) mc.player.displayClientMessage(warning, false);
                //#endif
            }
        }
        applied = choice;
        if (next == null && current == null) return;
        current = next;
        reload = Minecraft.getInstance().reloadResourcePacks();
    }

    private static InputStream open(int choice) throws IOException {
        if (choice < 2) return GameFont.class.getResourceAsStream("/assets/ghostvisuals/font/" +
                (choice == 0 ? "inter" : "jakarta") + ".ttf");
        Path file = DIR.resolve("custom.ttf");
        if (!Files.isRegularFile(file)) file = DIR.resolve("custom.otf");
        if (!Files.isRegularFile(file)) {
            try (var files = Files.list(DIR)) {
                file = files.filter(f -> f.getFileName().toString().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(ttf|otf)"))
                        .min(Comparator.naturalOrder()).orElse(file);
            }
        }
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 16777216)
            throw new IOException("Missing or oversized custom font");
        return Files.newInputStream(file);
    }

    /** Plain text only. Symbols and the icons of resource packs stay with the packs below. */
    private static boolean wanted(int c) {
        return c > 32 && c < 127 || c >= 0xaa && c < 0x530 && Character.isLetter(c)
                || "\u2026\u201c\u201d\u201e\u2018\u2019\u2013\u2014\u20ac\u00a3".indexOf(c) >= 0;
    }

    /**
     * The game reads TrueType files itself, which gives the best spacing. It refuses OpenType outlines
     * (most .otf files), so those are drawn onto a picture, like the game's own font.
     */
    private static Sheet build(InputStream input, int scale) throws Exception {
        byte[] file = input.readAllBytes();
        Font base = Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(file)).deriveFont(1000f);
        var frc = new FontRenderContext(null, true, true);
        double capital = -base.createGlyphVector(frc, "H").getVisualBounds().getMinY() / 1000;
        if (!base.canDisplay('H') || capital < .2) capital = .7;
        // capital letters as tall as Minecraft's: 7 of the 9 pixels of a line
        float size = Math.round(Math.min(16, 7 / capital) * scale) / (float) scale;
        boolean drawn = file.length > 4 && file[0] == 'O' && file[1] == 'T' && file[2] == 'T' && file[3] == 'O';
        JsonObject provider = new JsonObject();
        byte[] data = drawn ? picture(base.deriveFont(size * scale), scale, provider) : file;
        if (!drawn) {
            StringBuilder skip = new StringBuilder();
            for (int c = 0; c < 0x20000; c++) if (!wanted(c) && base.canDisplay(c)) skip.appendCodePoint(c);
            provider.addProperty("type", "ttf");
            provider.addProperty("file", "ghostvisuals:ghost.ttf");
            provider.addProperty("size", size);
            provider.addProperty("oversample", (float) scale);
            provider.addProperty("skip", skip.toString());
        }
        JsonArray providers = new JsonArray();
        providers.add(provider);
        JsonObject root = new JsonObject();
        root.add("providers", providers);
        return new Sheet(root.toString().getBytes(StandardCharsets.UTF_8), data,
                drawn ? "textures/font/ghost_latin.png" : "font/ghost.ttf");
    }

    private static byte[] picture(Font font, int scale, JsonObject provider) throws IOException {
        int cell = 12 * scale, columns = 16;
        StringBuilder chars = new StringBuilder();
        for (int c = 33; c < 0x2100; c++) if (wanted(c) && font.canDisplay(c)) chars.append((char) c);
        if (chars.isEmpty()) throw new IOException("No letters in this font");
        while (chars.length() % columns != 0) chars.append('\0');
        BufferedImage image = new BufferedImage(columns * cell, chars.length() / columns * cell, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        JsonArray rows = new JsonArray();
        try {
            g.setColor(Color.WHITE);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            var frc = g.getFontRenderContext();
            for (int i = 0; i < chars.length(); i++) {
                if (i % columns == 0) rows.add(chars.substring(i, i + columns));
                if (chars.charAt(i) == 0) continue;
                int x = i % columns * cell, y = i / columns * cell;
                var glyph = font.createGlyphVector(frc, chars.substring(i, i + 1));
                var box = glyph.getVisualBounds();
                g.setClip(x, y, cell, cell);
                var transform = g.getTransform();
                g.translate(x, y + 9 * scale);
                g.scale(Math.min(1, (cell - 1.0) / Math.max(1, box.getWidth())), 1);
                g.drawGlyphVector(glyph, (float) -box.getMinX(), 0);
                g.setTransform(transform);
            }
        } finally { g.dispose(); }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        provider.addProperty("type", "bitmap");
        provider.addProperty("file", "ghostvisuals:font/ghost_latin.png");
        provider.addProperty("height", 12);
        provider.addProperty("ascent", 9);
        provider.add("chars", rows);
        return bytes.toByteArray();
    }
}
