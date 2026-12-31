package com.ghostvisuals.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/** The photos behind the skies and menus: read in the background when first needed, dropped when out of use. */
public final class Photos {
    private static final long KEEP = 45_000_000_000L;
    private static final Map<String, Photo> LOADED = new HashMap<>();
    private static long swept;

    private static final class Photo {
        final Identifier id;
        long used;
        boolean ready;

        Photo(String name) {
            id = Identifier.fromNamespaceAndPath("ghostvisuals", "photo/" + name);
        }
    }

    private Photos() {}

    /** The texture of {@code photos/<name>.jpg} or, for {@code melee/...}, {@code back/...} and {@code hats/...}, {@code cosmetics/<name>.png}, or null until it is there. Render thread only. */
    public static Identifier get(String name) {
        long now = System.nanoTime();
        Photo photo = LOADED.get(name);
        if (photo == null) {
            photo = new Photo(name);
            LOADED.put(name, photo);
            read(name, photo);
        }
        photo.used = now;
        if (now - swept > 5_000_000_000L) {
            swept = now;
            LOADED.values().removeIf(p -> {
                if (!p.ready || now - p.used < KEEP) return false;
                Minecraft.getInstance().getTextureManager().release(p.id);
                return true;
            });
        }
        return photo.ready ? photo.id : null;
    }

    private static void read(String name, Photo photo) {
        Thread thread = new Thread(() -> {
            try {
                NativeImage image = decode(name);
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    mc.getTextureManager().register(photo.id, new DynamicTexture(() -> "ghostvisuals photo " + name, image));
                    photo.used = System.nanoTime();
                    photo.ready = true;
                });
            } catch (Throwable e) {
                // the plain colours stay on screen
                com.ghostvisuals.GhostMod.LOGGER.warn("Could not read the photo {}", name, e);
            }
        }, "GhostVisuals photo");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    private static NativeImage decode(String name) throws java.io.IOException {
        if (name.startsWith("own/")) return OwnPhotos.decode(Integer.parseInt(name.substring(4)), false);
        if (name.startsWith("own_small/")) return OwnPhotos.decode(Integer.parseInt(name.substring(10)), true);
        byte[] file;
        String path = name.startsWith("melee/") || name.startsWith("back/") || name.startsWith("hats/") ? "cosmetics/" + name + ".png" : "photos/" + name + ".jpg";
        try (InputStream in = Photos.class.getResourceAsStream("/assets/ghostvisuals/" + path)) {
            if (in == null) throw new java.io.FileNotFoundException(name);
            file = in.readAllBytes();
        }
        ByteBuffer data = MemoryUtil.memAlloc(file.length);
        ByteBuffer pixels = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            data.put(file).flip();
            var w = stack.mallocInt(1);
            var h = stack.mallocInt(1);
            pixels = STBImage.stbi_load_from_memory(data, w, h, stack.mallocInt(1), 4);
            if (pixels == null) throw new java.io.IOException(STBImage.stbi_failure_reason());
            NativeImage image = new NativeImage(w.get(0), h.get(0), false);
            int at = 0;
            for (int y = 0; y < h.get(0); y++) {
                for (int x = 0; x < w.get(0); x++, at += 4) {
                    image.setPixel(x, y, (pixels.get(at + 3) & 255) << 24 | (pixels.get(at) & 255) << 16 | (pixels.get(at + 1) & 255) << 8 | pixels.get(at + 2) & 255);
                }
            }
            return image;
        } finally {
            if (pixels != null) STBImage.stbi_image_free(pixels);
            MemoryUtil.memFree(data);
        }
    }
}
