package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A see-through cone hat that sits on the head and follows it. */
public final class ChinaHat extends Module {
    private final ModeSetting color = add(new ModeSetting("Color", WorldDraw.COLORS, 0));
    private final NumberSetting radius = add(new NumberSetting("Width", 0.62f, 0.35f, 1.1f, 0.01f));
    private final NumberSetting height = add(new NumberSetting("Height", 0.28f, 0.08f, 0.6f, 0.01f));
    private final NumberSetting opacity = add(new NumberSetting("Opacity", 0.55f, 0.15f, 1f, 0.05f));
    private final BooleanSetting others = add(new BooleanSetting("On other players", false));

    public ChinaHat() {
        super("ChinaHat", "A glowing cone hat on your head (seen in third person)", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) return;
        for (Player player : mc.level.players()) {
            boolean own = player == self;
            if (own && mc.options.getCameraType().isFirstPerson()) continue;
            if (!own && !others.get()) continue;
            if (player.isInvisible() || player.isSpectator() || player.distanceToSqr(self) > 48 * 48) continue;
            hat(ctx, player);
        }
    }

    private void hat(LevelRenderContext ctx, Player player) {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eyes = player.getEyePosition(partial);
        float yaw = (float) Math.toRadians(player.getViewYRot(partial));
        float pitch = (float) Math.toRadians(player.isFallFlying() || player.isSwimming() ? 0 : player.getViewXRot(partial));
        // the head turns around the neck, a little under the eyes
        Vector3f neck = WorldDraw.relative(eyes).add(0, -0.12f, 0);
        float armour = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty() ? 0 : 0.05f;
        float brim = 0.36f + armour, top = brim + height.get();
        int steps = 48;
        float r = radius.get(), alpha = opacity.get();
        Vector3f tip = head(neck, 0, top, 0, yaw, pitch);
        WorldDraw.submit(ctx, WorldDraw.WHITE, (m, vc) -> {
            for (int i = 0; i < steps; i++) {
                float a = WorldDraw.TAU * i / steps, b = WorldDraw.TAU * (i + 1) / steps;
                Vector3f pa = head(neck, (float) Math.cos(a) * r, brim, (float) Math.sin(a) * r, yaw, pitch);
                Vector3f pb = head(neck, (float) Math.cos(b) * r, brim, (float) Math.sin(b) * r, yaw, pitch);
                int ca = WorldDraw.color(color.getIndex(), i / (float) steps);
                int cb = WorldDraw.color(color.getIndex(), (i + 1) / (float) steps);
                // bright at the tip, deeper at the brim; drawn from both sides
                WorldDraw.quad(vc, m, tip, tip, pb, pa, WorldDraw.argb(alpha, WorldDraw.mix(ca, 0xFFFFFF, 0.45f)),
                        WorldDraw.argb(alpha * 0.8f, ca));
                WorldDraw.quad(vc, m, pa, pb, tip, tip, WorldDraw.argb(alpha * 0.8f, cb),
                        WorldDraw.argb(alpha, WorldDraw.mix(cb, 0xFFFFFF, 0.45f)));
                WorldDraw.line(vc, m, pa, pb, 0.008f, WorldDraw.argb(1, WorldDraw.mix(ca, 0xFFFFFF, 0.3f)));
            }
        });
    }

    private static Vector3f head(Vector3f neck, float x, float y, float z, float yaw, float pitch) {
        return new Vector3f(x, y, z).rotateX(pitch).rotateY(-yaw).add(neck);
    }
}
