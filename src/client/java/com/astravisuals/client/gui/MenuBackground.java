package com.astravisuals.client.gui;

import com.astravisuals.client.hud.MediaBridge;
import com.astravisuals.client.module.modules.visuals.Sky;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** The living background of the main menu: blurred album art, a flow in the accent colour or an ambience sky. */
final class MenuBackground {

    private MenuBackground() {}

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/menu_bg"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/menu_bg"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/menu_bg"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    // zenith, horizon, star strength (percent) in the order of the ambience styles
    private static final int[][] SKIES = {
            {0x300D32, 0xFF9953, 30}, {0x030C24, 0x367787, 100}, {0xA9BCD1, 0xFFFCF6, 0}, {0x1D0B49, 0xC598EB, 95},
            {0x825EA2, 0xFFD4C8, 35}, {0x103686, 0xB6F4FF, 55}, {0x060610, 0xB54939, 0}, {0x00416D, 0x84E9D1, 5},
            {0x803035, 0xFFDF90, 10}, {0x020415, 0x26366A, 100}, {0x444587, 0xFFC8DB, 65}, {0x0C101A, 0x9299A8, 70}};
    private static final int FLOW = 100;
    private static final Identifier BLUR_ID = Identifier.fromNamespaceAndPath("astravisuals", "media/menu_blur");
    private static final Identifier SOFT_ID = Identifier.fromNamespaceAndPath("astravisuals", "media/menu_blur_soft");

    private static Identifier blurredFrom;
    private static boolean blurReady;
    private static float pulse;
    /** The planet's current displacement, only while the main menu draws. */
    private static PlanetPoke pushed;

    /** @param choice index into {@code MenuOptions.BACKGROUNDS} */
    static void draw(GuiGraphicsExtractor ctx, int width, int height, int choice) {
        draw(ctx, width, height, choice, true);
    }

    /** True when this choice draws the ringed planet. */
    static boolean hasPlanet(int choice) {
        int id = choice - 2;
        return id == 3 || id == 6 || id == 9 || id == 11;
    }

    static void draw(GuiGraphicsExtractor ctx, int width, int height, int choice, PlanetPoke poke) {
        pushed = hasPlanet(choice) ? poke : null;
        draw(ctx, width, height, choice, true);
        pushed = null;
    }

    private static int last = -1;
    private static long changed;

    /** Zenith and horizon of a choice, for the picker. */
    static int[] colours(int choice) {
        if (choice >= 2) return new int[]{SKIES[choice - 2][0], SKIES[choice - 2][1]};
        int accent = Theme.isMono() ? 0x8E96A8 : Theme.accent() & 0xFFFFFF;
        return new int[]{Theme.mix(0xFF080910, 0xFF000000 | accent, .35f) & 0xFFFFFF, accent};
    }

    static void draw(GuiGraphicsExtractor ctx, int width, int height, int choice, boolean planet) {
        paint(ctx, width, height, choice, planet);
        long now = System.nanoTime();
        if (choice != last) {
            // a new sky comes up out of the dark instead of jumping in
            changed = last < 0 ? 0L : now;
            last = choice;
        }
        float rest = changed == 0L || !Theme.guiAnimations() ? 0f : 1f - (now - changed) / 4.5e8f;
        if (rest > 0f) ctx.fill(0, 0, width, height, Theme.withAlpha(0x05060A, .85f * rest * rest));
    }

    private static void paint(GuiGraphicsExtractor ctx, int width, int height, int choice, boolean planet) {
        Identifier cover = choice == 0 ? coverBlur() : null;
        if (cover != null) {
            drawCover(ctx, width, height, cover);
        } else if (choice >= 2) {
            int[] s = SKIES[Math.min(SKIES.length - 1, choice - 2)];
            sky(ctx, width, height, s[0], s[1], choice - 2 | (planet ? 0 : 32), s[2] / 100f);
            // bright skies get a veil so the white letters stay readable
            int h = s[1];
            float lum = ((h >> 16 & 255) * .3f + (h >> 8 & 255) * .6f + (h & 255) * .1f) / 255f;
            ctx.fill(0, 0, width, height, Theme.withAlpha(0x05060A, Math.max(0f, lum - .45f) * .65f));
        } else {
            boolean mono = Theme.isMono();
            int accent = mono ? 0x8E96A8 : Theme.accent() & 0xFFFFFF;
            int deep = Theme.mix(0xFF080910, 0xFF000000 | accent, mono ? .16f : .30f) & 0xFFFFFF;
            sky(ctx, width, height, deep, accent, FLOW, 0f);
        }
    }

    private static void drawCover(GuiGraphicsExtractor ctx, int width, int height, Identifier cover) {
        double t = System.currentTimeMillis() % 3_600_000L / 1000.0;
        float level = MediaBridge.get().isPlaying() ? MediaBridge.get().level() : 0f;
        pulse += (Math.min(1f, level) - pulse) * .08f;
        float diag = (float) Math.hypot(width, height);
        ctx.fill(0, 0, width, height, 0xFF07070A);
        layer(ctx, cover, width * .5f, height * .5f, diag * (1.08f + pulse * .05f), (float) (t * .030), 0xFF);
        // the two drifting copies fade out towards their edge, so no outline is ever visible
        layer(ctx, SOFT_ID, width * (.22f + .08f * (float) Math.sin(t * .11)), height * .30f,
                diag * (.95f + pulse * .10f), (float) (-t * .055), 0xC0);
        layer(ctx, SOFT_ID, width * .80f, height * (.72f + .08f * (float) Math.cos(t * .09)),
                diag * (.85f + pulse * .12f), (float) (t * .075), 0xB0);
        ctx.fill(0, 0, width, height, 0x55000000);
    }

    private static void layer(GuiGraphicsExtractor ctx, Identifier tex, float cx, float cy, float size,
                              float angle, int alpha) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, cy);
        ctx.pose().rotate(angle);
        ImgSdf.draw(ctx, tex, -size / 2f, -size / 2f, size, size, 0f, alpha << 24 | 0xFFFFFF);
        ctx.pose().popMatrix();
    }

    /** A small blurred copy of the current cover, rebuilt when the song changes. */
    private static Identifier coverBlur() {
        MediaBridge media = MediaBridge.get();
        Identifier cover = media.hasSession() ? media.thumbnail() : null;
        if (cover == null) return null;
        if (!cover.equals(blurredFrom)) {
            blurredFrom = cover;
            blurReady = false;
            Minecraft mc = Minecraft.getInstance();
            AbstractTexture texture = mc.getTextureManager().getTexture(cover);
            if (texture instanceof DynamicTexture dynamic && dynamic.getPixels() != null) {
                NativeImage blurred = blur(dynamic.getPixels());
                mc.getTextureManager().register(SOFT_ID,
                        new DynamicTexture(() -> "astravisuals menu blur soft", soften(blurred)));
                mc.getTextureManager().register(BLUR_ID,
                        new DynamicTexture(() -> "astravisuals menu blur", blurred));
                blurReady = true;
            }
        }
        return blurReady ? BLUR_ID : null;
    }

    private static NativeImage blur(NativeImage source) {
        int n = 64;
        int[][] px = new int[n * n][3];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int c = source.getPixel(x * source.getWidth() / n, y * source.getHeight() / n);
                px[y * n + x][0] = c >> 16 & 255;
                px[y * n + x][1] = c >> 8 & 255;
                px[y * n + x][2] = c & 255;
            }
        }
        for (int pass = 0; pass < 3; pass++) {
            px = box(px, n, 1, 0);
            px = box(px, n, 0, 1);
        }
        NativeImage out = new NativeImage(n, n, false);
        for (int i = 0; i < n * n; i++) {
            out.setPixel(i % n, i / n, 0xFF000000 | px[i][0] << 16 | px[i][1] << 8 | px[i][2]);
        }
        return out;
    }

    /** The same picture with opacity falling off from the middle to nothing at the rim. */
    private static NativeImage soften(NativeImage source) {
        int n = source.getWidth();
        NativeImage out = new NativeImage(n, n, false);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float dx = (x + .5f) / n * 2f - 1f, dy = (y + .5f) / n * 2f - 1f;
                float f = Math.clamp(1f - (float) Math.sqrt(dx * dx + dy * dy), 0f, 1f);
                f = f * f * (3f - 2f * f);
                out.setPixel(x, y, Math.round(f * 255f) << 24 | (source.getPixel(x, y) & 0xFFFFFF));
            }
        }
        return out;
    }

    private static int[][] box(int[][] in, int n, int dx, int dy) {
        int radius = 4;
        int[][] out = new int[n * n][3];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                for (int k = -radius; k <= radius; k++) {
                    int sx = Math.max(0, Math.min(n - 1, x + k * dx));
                    int sy = Math.max(0, Math.min(n - 1, y + k * dy));
                    for (int c = 0; c < 3; c++) out[y * n + x][c] += in[sy * n + sx][c];
                }
                for (int c = 0; c < 3; c++) out[y * n + x][c] /= radius * 2 + 1;
            }
        }
        return out;
    }

    private static void sky(GuiGraphicsExtractor ctx, int width, int height, int zenith, int horizon, int id,
                            float stars) {
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, 0, 0, width, height);
        if (bounds == null) return;
        int time = (int) (System.currentTimeMillis() / 20L % 32000L);
        PlanetPoke p = pushed;
        int shiftX = p == null ? 0 : fixed(p.shiftX(height));
        int shiftY = p == null ? 0 : fixed(p.shiftY(height));
        float squash = p == null ? 0f : p.squash();
        float spin = p == null ? 0f : (float) (Math.IEEEremainder(p.spin(), Math.PI * 2) / Math.PI);
        ctx.guiRenderState.addGuiElement(new State(pose, width, height, id << 24 | zenith, horizon, time, stars,
                shiftX, shiftY, squash, spin, ctx.scissorStack.peek(), bounds));
    }

    /** A small signed length as a short. */
    private static int fixed(float value) {
        return Math.clamp(Math.round(value * 16384f), -32000, 32000);
    }

    private record State(Matrix3x2fc pose, float w, float h, int color, int horizon, int time, float stars,
                         int shiftX, int shiftY, float squash, float spin, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            float a = w / Math.max(1f, h);
            vertex(vc, 0, 0, -a, 1);
            vertex(vc, 0, h, -a, -1);
            vertex(vc, w, h, a, -1);
            vertex(vc, w, 0, a, 1);
        }

        private void vertex(VertexConsumer vc, float px, float py, float u, float v) {
            vc.addVertexWith2DPose(pose, px, py)
                    .setColor(color)
                    .setUv(u, v)
                    .setUv1((short) ((horizon >> 8 & 0xF800) | (horizon >> 5 & 0x07E0) | (horizon >> 3 & 0x1F)), shiftX)
                    .setUv2(shiftY, time)
                    .setNormal(stars, squash, spin);
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }
    }
}
