package com.ghostvisuals.client.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;

/**
 * Copy of the frame as it is right before the GUI pass (the world without any menus). Glass panels sample it
 * to blur and refract what is behind them.
 */
public final class GlassBackdrop {

    private static GpuTexture texture;
    private static GpuTextureView view;
    private static int width;
    private static int height;
    private static boolean wanted;
    private static int failures;
    private static long retryAt;

    private GlassBackdrop() {}

    /** Ask for a copy in the current frame (call while extracting the GUI). */
    public static void request() {
        wanted = true;
    }

    public static GpuTextureView view() {
        return view;
    }

    /** Copy right away (main menu: after its background is drawn, before its glass panels). */
    public static void copyNow() {
        wanted = true;
        beforeGui();
    }

    /** True when the copy exists and still matches the window size. */
    static boolean ready() {
        if (view == null || failures != 0) return false;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTexture src = main.getColorTexture();
        return src != null && texture.getFormat() == src.getFormat() && src.getWidth(0) == width && src.getHeight(0) == height;
    }

    /** Called by the mixin at the very start of the GUI pass. */
    public static void beforeGui() {
        if (!wanted || failures >= 3 || failures > 0 && System.nanoTime() - retryAt < 0) return;
        wanted = false;
        try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTexture src = main.getColorTexture();
            if (src == null) return;
            int w = src.getWidth(0), h = src.getHeight(0);
            if (w <= 0 || h <= 0) return;
            if (failures != 0 || texture == null || w != width || h != height || texture.getFormat() != src.getFormat()) {
                release();
                texture = RenderSystem.getDevice().createTexture("ghostvisuals glass backdrop",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, src.getFormat(), w, h, 1, 1);
                view = RenderSystem.getDevice().createTextureView(texture);
                width = w;
                height = h;
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(src, texture, 0, 0, 0, 0, 0, w, h);
            failures = 0;
        } catch (Throwable t) {
            failures++;
            retryAt = System.nanoTime() + 5_000_000_000L;
            // A queued GUI element may still hold this view until the end of the pass.
            if (view == null || failures > 1) release();
            com.ghostvisuals.GhostMod.LOGGER.warn("Glass backdrop copy failed, falling back to solid", t);
        }
    }

    private static void release() {
        try {
            if (view != null) view.close();
        } catch (Throwable ignored) {
        }
        try {
            if (texture != null) texture.close();
        } catch (Throwable ignored) {
        }
        view = null;
        texture = null;
    }
}
