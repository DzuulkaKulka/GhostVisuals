package com.ghostvisuals.client.gui;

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
    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");
    private static final int WM_GETICON = 0x7F, WM_SETICON = 0x80, GCLP_HICON = -14, GCLP_HICONSM = -34;
    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256};

    /** Two own copies of the big and small icon: they outlive the ones GLFW frees, and a changed handle makes the taskbar look again. */
    private static final Pointer[][] COPIES = new Pointer[2][];
    private static int ticks, turn;

    private WindowBrand() {}

    public static void apply(long window) {
        try {
            icon(window);
            if (WINDOWS) keep(window);
        } catch (Throwable t) {
            LOG.warn("Window icon not changed", t);
        }
        ticks = 0;
        try {
            darkTitleBar(window);
        } catch (Throwable t) {
            LOG.warn("Dark title bar not set", t);
        }
    }

    /**
     * The taskbar asks the window for its icon and gives up when the game is busy loading. It then takes the icon of the
     * window class, a blank Windows one by default. That one needs no answer from the game, so it gets the ghost too.
     */
    private static void keep(long window) {
        long hwnd = GLFWNativeWin32.glfwGetWin32Window(window);
        if (hwnd == 0L) return;
        Pointer handle = new Pointer(hwnd);
        if (COPIES[0] == null) {
            Function get = Function.getFunction("user32", "SendMessageW"), copy = Function.getFunction("user32", "CopyIcon");
            Pointer[][] made = new Pointer[2][2];
            for (Pointer[] pair : made) {
                for (int size = 0; size < 2; size++) {
                    Pointer icon = get.invokePointer(new Object[] {handle, WM_GETICON, new Pointer(size), Pointer.NULL});
                    pair[size] = icon == null ? null : copy.invokePointer(new Object[] {icon});
                    if (pair[size] == null) return;
                }
            }
            COPIES[0] = made[0];
            COPIES[1] = made[1];
        }
        Function set = Function.getFunction("user32", "SetClassLongPtrW");
        set.invokePointer(new Object[] {handle, GCLP_HICON, COPIES[0][1]});
        set.invokePointer(new Object[] {handle, GCLP_HICONSM, COPIES[0][0]});
    }

    /** The window was made new or went in or out of fullscreen: its taskbar button is new as well. */
    public static void modeChanged() {
        ticks = 0;
    }

    /** Shows the icon to the taskbar a few more times once the game answers again. */
    public static void tick(long window) {
        if (ticks > 600 || !WINDOWS || COPIES[0] == null) return;
        ticks++;
        if (ticks != 1 && ticks != 40 && ticks != 200 && ticks != 600) return;
        try {
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(window);
            if (hwnd == 0L) return;
            Pointer[] pair = COPIES[turn ^= 1];
            Function send = Function.getFunction("user32", "SendMessageW");
            for (int size = 0; size < 2; size++) {
                send.invokePointer(new Object[] {new Pointer(hwnd), WM_SETICON, new Pointer(size), pair[size]});
            }
        } catch (Throwable t) {
            ticks = 601;
            LOG.warn("Window icon not repeated", t);
        }
    }

    private static void icon(long window) throws Exception {
        NativeImage[] scaled = new NativeImage[SIZES.length];
        try (InputStream in = WindowBrand.class.getResourceAsStream("/assets/ghostvisuals/icon.png");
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
        if (!WINDOWS) return;
        long hwnd = GLFWNativeWin32.glfwGetWin32Window(window);
        if (hwnd == 0L) return;
        // DWMWA_USE_IMMERSIVE_DARK_MODE = 20
        Function set = Function.getFunction("dwmapi", "DwmSetWindowAttribute");
        set.invokeInt(new Object[] {new Pointer(hwnd), 20, new IntByReference(1), 4});
    }
}
