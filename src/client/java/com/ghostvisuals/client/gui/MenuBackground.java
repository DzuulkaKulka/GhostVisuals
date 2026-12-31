package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.hud.MediaBridge;
import com.ghostvisuals.client.module.modules.visuals.Sky;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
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

/** The living background of the main menu: blurred album art, a flow in the accent colour or a photo that moves. */
final class MenuBackground {

    private MenuBackground() {}

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("ghostvisuals", "pipeline/menu_bg"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/menu_bg"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/menu_bg"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    private static final RenderPipeline PHOTO = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("ghostvisuals", "pipeline/menu_photo"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/menu_photo"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/menu_photo"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    /** An own picture gets the slow drift, but none of the effects made for one of our photos. */
    private static final int OWN_LOOK = 60;
    private static final Identifier BLUR_ID = Identifier.fromNamespaceAndPath("ghostvisuals", "media/menu_blur");
    private static final Identifier SOFT_ID = Identifier.fromNamespaceAndPath("ghostvisuals", "media/menu_blur_soft");

    private static Identifier blurredFrom;
    private static boolean blurReady;
    private static float pulse;
    /** What is on screen, what it covers while it fades in, and since when. */
    private static int front = -1, back = -1;
    private static long changed;
    private static float leanX, leanY;
    private static long leaned;

    /** Two colours of a choice without a photo, for the picker. */
    static int[] colours(int choice) {
        if (MenuOptions.own(choice)) return new int[]{0x15171F, 0x2A2E3A};
        if (choice >= 2) return new int[]{Sky.previewColor(choice - 2, false) & 0xFFFFFF, Sky.previewColor(choice - 2, true) & 0xFFFFFF};
        int accent = Theme.isMono() ? 0x8E96A8 : Theme.accent() & 0xFFFFFF;
        return new int[]{Theme.mix(0xFF080910, 0xFF000000 | accent, .35f) & 0xFFFFFF, accent};
    }

    /** The small picture of a choice for the picker, or null while there is none. */
    static Identifier thumb(int choice) {
        return choice < 2 ? null : MenuOptions.own(choice) ? Photos.get("own_small/" + (choice - MenuOptions.BACKGROUNDS.length))
                : Photos.get("thumb/" + Sky.photoName(choice - 2));
    }

    private static Identifier photo(int choice) {
        if (MenuOptions.own(choice)) return Photos.get("own/" + (choice - MenuOptions.BACKGROUNDS.length));
        return Photos.get("menu/" + Sky.photoName(choice - 2));
    }

    /** @param choice see {@link MenuOptions#choice()} */
    static void draw(GuiGraphicsExtractor ctx, int width, int height, int choice) {
        long now = System.nanoTime();
        boolean animate = Theme.guiAnimations();
        lean(now, animate);
        if (choice != front && (choice < 2 || photo(choice) != null)) {
            // a new picture comes up over the old one, and only once it is there
            back = front;
            front = choice;
            changed = now;
        }
        float shown = !animate ? 1f : Math.min(1f, (now - changed) / 5.5e8f);
        shown = shown * shown * (3f - 2f * shown);
        if (front < 0) {
            ctx.fillGradient(0, 0, width, height, Theme.mix(0xFF05060A, 0xFF000000 | colours(choice)[0], .5f),
                    Theme.mix(0xFF05060A, 0xFF000000 | colours(choice)[1], .35f));
        } else if (front < 2) {
            paint(ctx, width, height, front, 1f);
            if (shown < 1f) ctx.fill(0, 0, width, height, Theme.withAlpha(0x05060A, .85f * (1f - shown)));
        } else {
            if (shown < 1f) {
                if (back < 0) ctx.fill(0, 0, width, height, 0xFF05060A);
                else paint(ctx, width, height, back, 1f);
            }
            paint(ctx, width, height, front, shown);
        }
    }

    /** The near part of a photo leans a little after the pointer. */
    private static void lean(long now, boolean animate) {
        Minecraft mc = Minecraft.getInstance();
        float dt = Math.min(.1f, (now - leaned) / 1e9f);
        leaned = now;
        float x = 0f, y = 0f;
        if (animate) {
            x = Math.clamp((float) (mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth())) * 2f - 1f, -1f, 1f);
            y = 1f - Math.clamp((float) (mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight())) * 2f, 0f, 2f);
        }
        float k = 1f - (float) Math.exp(-dt * 3.2f);
        leanX += (x - leanX) * k;
        leanY += (y - leanY) * k;
    }

    private static void paint(GuiGraphicsExtractor ctx, int width, int height, int choice, float alpha) {
        if (choice >= 2) {
            Identifier photo = photo(choice);
            if (photo == null) ctx.fill(0, 0, width, height, 0xFF05060A);
            else picture(ctx, width, height, photo, MenuOptions.own(choice) ? OWN_LOOK : choice - 2, alpha);
            return;
        }
        Identifier cover = choice == 0 ? coverBlur() : null;
        if (cover != null) {
            drawCover(ctx, width, height, cover);
        } else {
            boolean mono = Theme.isMono();
            int accent = mono ? 0x8E96A8 : Theme.accent() & 0xFFFFFF;
            int deep = Theme.mix(0xFF080910, 0xFF000000 | accent, mono ? .16f : .30f) & 0xFFFFFF;
            flow(ctx, width, height, deep, accent);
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
        try {
            ctx.pose().translate(cx, cy);
            ctx.pose().rotate(angle);
            ImgSdf.draw(ctx, tex, -size / 2f, -size / 2f, size, size, 0f, alpha << 24 | 0xFFFFFF);
        } finally {
            ctx.pose().popMatrix();
        }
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
                        new DynamicTexture(() -> "ghostvisuals menu blur soft", soften(blurred)));
                mc.getTextureManager().register(BLUR_ID,
                        new DynamicTexture(() -> "ghostvisuals menu blur", blurred));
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

    private static void flow(GuiGraphicsExtractor ctx, int width, int height, int deep, int accent) {
        int time = (int) (System.currentTimeMillis() / 20L % 32000L);
        short packed = (short) ((accent >> 8 & 0xF800) | (accent >> 5 & 0x07E0) | (accent >> 3 & 0x1F));
        add(ctx, width, height, 0xFF000000 | deep, packed, 0, 0, time, 1f, PIPELINE, TextureSetup.noTexture());
    }

    private static void picture(GuiGraphicsExtractor ctx, int width, int height, Identifier photo, int id, float alpha) {
        // the colour carries the clock in milliseconds
        int time = Theme.guiAnimations() ? (int) (System.currentTimeMillis() % 7_200_000L) : 1_000_000;
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(photo);
        add(ctx, width, height, id << 24 | time, 0, Math.round(leanX * 16384f), Math.round(leanY * 16384f), 0, alpha, PHOTO,
                TextureSetup.singleTexture(texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
    }

    private static void add(GuiGraphicsExtractor ctx, int width, int height, int color, int packed, int leanX, int leanY,
                            int time, float alpha, RenderPipeline pipeline, TextureSetup texture) {
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, 0, 0, width, height);
        if (bounds == null) return;
        ctx.guiRenderState.addGuiElement(new State(pose, width, height, color, packed, leanX, leanY, time, alpha,
                pipeline, texture, ctx.scissorStack.peek(), bounds));
    }

    private record State(Matrix3x2fc pose, float w, float h, int color, int packed, int leanX, int leanY, int time,
                         float alpha, RenderPipeline pipeline, TextureSetup textureSetup, ScreenRectangle scissorArea,
                         ScreenRectangle bounds) implements GuiElementRenderState {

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
                    .setUv1(packed, leanX)
                    .setUv2(leanY, time)
                    .setNormal(alpha, 0f, 0f);
        }
    }
}
