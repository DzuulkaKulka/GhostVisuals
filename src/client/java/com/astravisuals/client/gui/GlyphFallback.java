package com.astravisuals.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.astravisuals.AstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Characters missing from the baked atlases (Japanese, Korean, Arabic, symbols...) are drawn once with the
 * system fonts, turned into a distance field and cached, so they render with the same shader as the rest.
 */
final class GlyphFallback {

    private GlyphFallback() {}

    static final int PAGE = 1024;
    static final float RANGE = 7f;
    private static final int CELL = 64;
    private static final int EM = 44;
    private static final int PER_ROW = PAGE / CELL;
    private static final int MAX_PAGES = 8;
    private static final int SS = 2;

    private static final String[] FAMILIES = {Font.DIALOG, "Segoe UI Symbol", "Segoe UI Emoji", "Yu Gothic UI",
            "Malgun Gothic", "Microsoft YaHei", "Nirmala UI", "Leelawadee UI", "Ebrima", "Segoe UI Historic"};

    /** Plane bounds are in em units (y up), u/v in atlas pixels (y down). page &lt; 0 means nothing to draw. */
    record Glyph(float advance, int page, float pl, float pb, float pr, float pt, int u, int v, int w, int h) {}

    private static final class Page {
        final NativeImage image = new NativeImage(PAGE, PAGE, true);
        final Identifier id;
        final DynamicTexture texture;
        boolean dirty;
        int used;

        Page(int index) {
            id = Identifier.fromNamespaceAndPath("astravisuals", "glyphs/page_" + index);
            texture = new DynamicTexture(() -> "astravisuals glyphs", image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
    }

    private static final Map<Integer, Glyph> CACHE = new HashMap<>();
    private static final List<Page> PAGES = new ArrayList<>();
    private static final Glyph BLANK = new Glyph(0f, -1, 0, 0, 0, 0, 0, 0, 0, 0);

    /** Null when no installed font has the character. */
    static Glyph get(int cp) {
        Glyph g = CACHE.get(cp);
        if (g == null && !CACHE.containsKey(cp)) {
            try {
                g = bake(cp);
            } catch (Throwable t) {
                AstraMod.LOGGER.debug("No glyph for {}: {}", cp, t.toString());
            }
            CACHE.put(cp, g);
        }
        return g;
    }

    static Identifier texture(int page) {
        Page p = PAGES.get(page);
        if (p.dirty) {
            p.dirty = false;
            p.texture.upload();
        }
        return p.id;
    }

    private static Glyph bake(int cp) {
        int type = Character.getType(cp);
        if (type == Character.FORMAT || type == Character.CONTROL || (cp >= 0xFE00 && cp <= 0xFE0F)) return BLANK;
        Font font = null;
        for (String family : FAMILIES) {
            Font f = new Font(family, Font.PLAIN, EM * SS);
            if (f.canDisplay(cp)) {
                font = f;
                break;
            }
        }
        if (font == null) return null;

        FontRenderContext frc = new FontRenderContext(null, true, true);
        GlyphVector vector = font.createGlyphVector(frc, Character.toChars(cp));
        float advance = vector.getGlyphMetrics(0).getAdvanceX() / (EM * SS);
        Rectangle2D box = vector.getVisualBounds();
        if (box.getWidth() <= 0 || box.getHeight() <= 0) return new Glyph(advance, -1, 0, 0, 0, 0, 0, 0, 0, 0);

        int pad = (int) Math.ceil(RANGE / 2f) + 1;
        int w = Math.min(CELL, (int) Math.ceil(box.getWidth() / SS) + pad * 2);
        int h = Math.min(CELL, (int) Math.ceil(box.getHeight() / SS) + pad * 2);
        int bw = w * SS, bh = h * SS;
        BufferedImage img = new BufferedImage(bw, bh, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.fill(vector.getOutline((float) (pad * SS - box.getX()), (float) (pad * SS - box.getY())));
        g2.dispose();

        float[] outside = new float[bw * bh];
        float[] inside = new float[bw * bh];
        var raster = img.getRaster();
        for (int y = 0; y < bh; y++) {
            for (int x = 0; x < bw; x++) {
                boolean in = raster.getSample(x, y, 0) >= 128;
                outside[y * bw + x] = in ? 0f : 1e9f;
                inside[y * bw + x] = in ? 1e9f : 0f;
            }
        }
        transform(outside, bw, bh);
        transform(inside, bw, bh);

        if (PAGES.isEmpty() || PAGES.get(PAGES.size() - 1).used >= PER_ROW * PER_ROW) {
            if (PAGES.size() >= MAX_PAGES) return null;
            PAGES.add(new Page(PAGES.size()));
        }
        int index = PAGES.size() - 1;
        Page page = PAGES.get(index);
        int u = (page.used % PER_ROW) * CELL, v = (page.used / PER_ROW) * CELL;
        page.used++;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = (y * SS + SS / 2) * bw + x * SS + SS / 2;
                float dist = (float) (Math.sqrt(inside[i]) - Math.sqrt(outside[i])) / SS;
                int value = Math.max(0, Math.min(255, Math.round((0.5f + dist / RANGE) * 255f)));
                page.image.setPixel(u + x, v + y, value << 24 | value << 16 | value << 8 | value);
            }
        }
        page.dirty = true;

        float left = (float) (box.getX() / SS - pad) / EM;
        float top = (float) (-box.getY() / SS + pad) / EM;
        return new Glyph(advance, index, left, top - (float) h / EM, left + (float) w / EM, top, u, v, w, h);
    }

    /** Squared Euclidean distance transform (Felzenszwalb and Huttenlocher), in place. */
    private static void transform(float[] grid, int w, int h) {
        int n = Math.max(w, h);
        float[] f = new float[n], z = new float[n + 1];
        int[] v = new int[n];
        for (int x = 0; x < w; x++) line(grid, x, w, h, f, v, z);
        for (int y = 0; y < h; y++) line(grid, y * w, 1, w, f, v, z);
    }

    private static void line(float[] grid, int offset, int stride, int length, float[] f, int[] v, float[] z) {
        for (int q = 0; q < length; q++) f[q] = grid[offset + q * stride];
        int k = 0;
        v[0] = 0;
        z[0] = -Float.MAX_VALUE;
        z[1] = Float.MAX_VALUE;
        for (int q = 1; q < length; q++) {
            float s;
            while (true) {
                int p = v[k];
                s = ((f[q] + (float) q * q) - (f[p] + (float) p * p)) / (2f * (q - p));
                if (s > z[k] || k == 0) break;
                k--;
            }
            if (s > z[k]) k++;
            v[k] = q;
            z[k] = s;
            z[k + 1] = Float.MAX_VALUE;
        }
        k = 0;
        for (int q = 0; q < length; q++) {
            while (z[k + 1] < q) k++;
            int p = v[k];
            grid[offset + q * stride] = (float) (q - p) * (q - p) + f[p];
        }
    }
}
