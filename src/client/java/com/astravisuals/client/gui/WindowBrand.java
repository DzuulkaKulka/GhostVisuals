package com.astravisuals.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.sun.jna.Function;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import java.io.InputStream;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** GhostVisuals icon and dark title bar for the game window. */
public final class WindowBrand {
    private static final Logger LOG = LoggerFactory.getLogger("GhostVisuals");
    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256};

    private WindowBrand() {}

    public static void apply(long window) {
        try {
            icon(window);
        } catch (Throwable t) {
            LOG.warn("Window icon not changed", t);
        }
        try {
            darkTitleBar(window);
        } catch (Throwable t) {
            LOG.warn("Dark title bar not set", t);
        }
    }

    private static void icon(long window) throws Exception {
        NativeImage[] scaled = new NativeImage[SIZES.length];
        try (InputStream in = WindowBrand.class.getResourceAsStream("/assets/astravisuals/icon.png");
             NativeImage full = NativeImage.read(in);
             GLFWImage.Buffer images = GLFWImage.malloc(SIZES.length)) {
            for (int i = 0; i < SIZES.length; i++) {
                int size = SIZES[i];
                scaled[i] = new NativeImage(size, size, false);
                full.resizeSubRectTo(0, 0, full.getWidth(), full.getHeight(), scaled[i]);
                images.position(i).width(size).height(size);
                images.pixels(MemoryUtil.memByteBuffer(scaled[i].getPointer(), size * size * 4));
            }
            images.position(0);
            GLFW.glfwSetWindowIcon(window, images);
        } finally {
            for (NativeImage image : scaled) {
                if (image != null) image.close();
            }
        }
    }

    private static void darkTitleBar(long window) {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return;
        long hwnd = GLFWNativeWin32.glfwGetWin32Window(window);
        if (hwnd == 0L) return;
        // DWMWA_USE_IMMERSIVE_DARK_MODE = 20
        Function set = Function.getFunction("dwmapi", "DwmSetWindowAttribute");
        set.invokeInt(new Object[] {new Pointer(hwnd), 20, new IntByReference(1), 4});
    }
}
