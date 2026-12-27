package com.ghostvisuals.client.module;

import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.KeySetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Brings the view closer while a key is held; the wheel changes how close, instead of the hotbar slot. */
public final class Zoom extends Module {
    private static final float MIN = 1.5f, MAX = 50f, STEP = 1.18f;
    private static Zoom instance;

    private final KeySetting key = add(new KeySetting("Zoom key", GLFW.GLFW_KEY_C));
    private final ModeSetting mode = add(new ModeSetting("Key works as", new String[] {"Hold", "Toggle"}, 0));
    private final NumberSetting start = add(new NumberSetting("Zoom distance", 4f, 2f, 30f, .5f, "x"));
    private final BooleanSetting scroll = add(new BooleanSetting("Scroll changes distance", true));
    private final BooleanSetting remember = add(new BooleanSetting("Remember scrolled distance", false).showWhen(scroll::get));
    private final BooleanSetting smooth = add(new BooleanSetting("Smooth zoom", true));
    private final BooleanSetting slowMouse = add(new BooleanSetting("Slower mouse while zoomed", true));

    /** How close the player wants to be right now, and how close the picture already is. */
    private float wanted = 4f, shown = 1f;
    private boolean active, down, scrolled;
    private long last;

    public Zoom() {
        super("Zoom", "Hold a key, scroll to change the distance", Category.VISUALS);
        instance = this;
    }

    @Override
    protected void onDisable() {
        active = false;
    }

    private void update() {
        Minecraft mc = Minecraft.getInstance();
        boolean playing = isEnabled() && mc.player != null && mc.gui.screen() == null && mc.gui.overlay() == null;
        boolean now = playing && key.get() > 0 && InputConstants.isKeyDown(mc.getWindow(), key.get());
        boolean on = !playing ? active && mode.getIndex() == 1 && isEnabled() && mc.player != null
                : mode.getIndex() == 0 ? now : now && !down ? !active : active;
        down = now;
        if (on && !active && !(remember.get() && scroll.get() && scrolled)) wanted = start.get();
        active = on;

        long time = System.nanoTime();
        float dt = last == 0 ? 0f : Math.min(.1f, (time - last) / 1e9f);
        last = time;
        float target = active ? wanted : 1f;
        if (!smooth.get()) {
            shown = target;
            return;
        }
        // eased in steps of "times closer", so 2x to 4x feels the same as 10x to 20x
        double gap = Math.log(target / shown);
        shown = Math.abs(gap) < .001 ? target : (float) (shown * Math.exp(gap * (1 - Math.exp(-dt * 16f))));
    }

    /** The field of view to draw the world with, in degrees. */
    public static float fov(float vanilla) {
        if (instance == null) return vanilla;
        instance.update();
        if (instance.shown == 1f) return vanilla;
        return (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(vanilla) / 2) / instance.shown));
    }

    /** How much of the mouse movement is left, so the picture under the crosshair moves at the usual speed. */
    public static double turn(double amount) {
        return instance != null && instance.shown > 1f && instance.slowMouse.get() ? amount / instance.shown : amount;
    }

    /** True when the wheel was used for the zoom. */
    public static boolean scrolled(double amount) {
        Zoom z = instance;
        if (z == null || !z.active || !z.isEnabled() || !z.scroll.get()) return false;
        z.scrolled = true;
        z.wanted = (float) Math.clamp(z.wanted * Math.pow(STEP, Math.clamp(amount, -3, 3)), MIN, MAX);
        return true;
    }
}
