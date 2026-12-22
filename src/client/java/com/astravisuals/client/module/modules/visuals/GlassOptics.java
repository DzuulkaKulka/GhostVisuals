package com.astravisuals.client.module.modules.visuals;


import com.astravisuals.client.module.setting.NumberSetting;
import com.astravisuals.client.hud.Spring;
import com.astravisuals.client.gui.Theme;
import net.minecraft.client.Minecraft;

public final class GlassOptics {
    public static final GlassOptics current = new GlassOptics();
    public final NumberSetting thickness = percent("Thickness", 105, 25, 160);
    public final NumberSetting refraction = percent("Refraction", 65, 0, 100);
    public final NumberSetting gloss = percent("Gloss", 65, 0, 100);
    public final NumberSetting blur = percent("Blur", 85, 0, 135);
    public final NumberSetting contrast = percent("Adaptive contrast", 75, 0, 100);
    private final Spring x = new Spring(.35f, 175f, 21f), y = new Spring(.25f, 175f, 21f);
    private long last;
    private int packed;

    private NumberSetting percent(String name, int value, int min, int max) {
        return new NumberSetting(name, value, min, max, 5, "%");
    }

    private GlassOptics() {}
    public final java.util.List<NumberSetting> controls = java.util.List.of(thickness, refraction, gloss, blur, contrast);
    private final float[] defaults = {thickness.get(), refraction.get(), gloss.get(), blur.get(), contrast.get()};
    public void reset() {
        for (int i=0; i<controls.size(); i++) controls.get(i).set(defaults[i]);
    }

    public static boolean active() {
        return Theme.background() == 3;
    }

    // RG encodes light position. The two nibbles of B carry gloss and contrast.
    public int light() {
        long now = System.nanoTime();
        if (last != 0 && now - last < 1_000_000L) return packed;
        float dt = Math.min(.05f, (now - last) * 1e-9f);
        last = now;
        Minecraft mc = Minecraft.getInstance();
        float u = .35f, v = .25f;
        if (Theme.guiAnimations()) {
            if (mc.gui.screen() == null && mc.player != null) {
                u = .5f + .44f * (float)Math.sin(Math.toRadians(mc.player.getYRot()));
                v = .32f + .28f * (float)Math.sin(Math.toRadians(mc.player.getXRot()));
            } else {
                u = (float)mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth());
                v = (float)mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight());
            }
            u = x.update(Math.clamp(u, 0f, 1f), dt);
            v = y.update(Math.clamp(v, 0f, 1f), dt);
        }
        packed = (Math.round(Math.clamp(u, 0f, 1f)*255) << 16)
                | (Math.round(Math.clamp(v, 0f, 1f)*255) << 8)
                | (Math.round(gloss.get()*.15f) << 4) | Math.round(contrast.get()*.15f);
        return packed;
    }
}
