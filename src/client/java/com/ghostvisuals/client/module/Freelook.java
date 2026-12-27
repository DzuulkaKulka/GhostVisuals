package com.ghostvisuals.client.module;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/**
 * The mouse turns only the camera, the player keeps facing (and walking) the same way.
 * So you can look around, or behind you, while running forward.
 */
public final class Freelook extends Module {
    private static Freelook instance;
    private static float yaw, pitch;
    private static boolean captured;
    private CameraType previous = CameraType.FIRST_PERSON;

    public Freelook() {
        super("Freelook", "Look around with the mouse while your character keeps its direction", Category.MOVEMENT);
        instance = this;
    }

    /** Some servers treat a free camera as an unfair advantage. */
    @Override public boolean isRisky() {
        return true;
    }

    @Override public boolean isQuiet() {
        return true;
    }

    public static boolean active() {
        return instance != null && instance.isEnabled() && !SafeMode.isOn();
    }

    /** Mouse movement turns only the camera while active. */
    public static void turn(double dy, double dx) {
        capture(Minecraft.getInstance());
        yaw = (yaw + (float) dy * 0.15f) % 360f;
        pitch = Math.max(-90f, Math.min(90f, pitch + (float) dx * 0.15f));
    }

    public static float cameraYaw(float original) {
        return captured && active() ? yaw : original;
    }

    public static float cameraPitch(float original) {
        return captured && active() ? pitch : original;
    }

    private static void capture(Minecraft mc) {
        if (!captured && mc.player != null) {
            yaw = mc.player.getYRot();
            pitch = mc.player.getXRot();
            captured = true;
        }
    }

    @Override protected void onEnable() {
        captured = false;
        Minecraft mc = Minecraft.getInstance();
        previous = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        capture(mc);
    }

    @Override protected void onDisable() {
        captured = false;
        Minecraft.getInstance().options.setCameraType(previous);
    }

    @Override public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        capture(mc);
        // F5 would flip the camera to the front, which cannot be locked: keep the back view.
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }
}
