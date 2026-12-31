package com.ghostvisuals.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

/**
 * A copy of the finished frame (taken right after the GUI has been drawn into the main target).
 * The shatter animation textures its shards with it, so the pieces show the real menu.
 */
public final class ShardSnapshot {

    private static GpuTexture texture;
    private static GpuTextureView view;
    private static int width;
    private static int height;

    private static boolean pending;
    private static boolean ready;
    private static boolean failed;

    private ShardSnapshot() {}

    /** Asks for the next fully rendered frame to be copied. */
    public static void request() {
        pending = true;
        ready = false;
        failed = false;
    }

    public static boolean ready() {
        return ready;
    }

    public static boolean failed() {
        return failed;
    }

    public static GpuTextureView view() {
        return view;
    }

    /** Called by the mixin straight after the GUI pass of every frame. */
    public static void onGuiRendered() {
        if (!pending) return;
        pending = false;
        try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTexture src = main.getColorTexture();
            if (src == null) {
                failed = true;
                return;
            }
            int w = src.getWidth(0);
            int h = src.getHeight(0);
            if (w <= 0 || h <= 0) {
                failed = true;
                return;
            }
            if (texture == null || w != width || h != height || texture.getFormat() != src.getFormat()) {
                release();
                texture = RenderSystem.getDevice().createTexture("ghostvisuals shard snapshot",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, src.getFormat(), w, h, 1, 1);
                view = RenderSystem.getDevice().createTextureView(texture);
                width = w;
                height = h;
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(src, texture, 0, 0, 0, 0, 0, w, h);
            ready = true;
        } catch (Throwable t) {
            release();
            failed = true;
            com.ghostvisuals.GhostMod.LOGGER.warn("Shard snapshot failed", t);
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
