package com.astravisuals.client.module;

import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.modules.visuals.KillEffects;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/** Lines from the crosshair to every player the client renders. Only usable with Safe Mode off. */
public final class Tracers extends Module {
    private final ColorSetting tint = add(new ColorSetting("Color"));

    public Tracers() {
        super("Tracers", "Lines from the crosshair to every player", Category.VISUALS);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("astravisuals", "tracers"), this::render);
    }

    @Override
    public boolean isRisky() {
        return true;
    }

    private void render(GuiGraphicsExtractor ctx, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || SafeMode.isOn() || mc.level == null || mc.player == null || mc.gui.hud.isHidden()) return;
        var camera = mc.gameRenderer.mainCamera();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float cx = mc.getWindow().getGuiScaledWidth() / 2f, cy = mc.getWindow().getGuiScaledHeight() / 2f;
        int color = Theme.withAlpha(0xFF000000 | tint.rgb(Theme.highlight(), 0), .85f);

        for (Player p : mc.level.players()) {
            if (p == mc.player || p == mc.getCameraEntity() || !p.isAlive() || p.isSpectator()
                    || p.isInvisibleTo(mc.player) || KillEffects.isBody(p)) continue;
            var target = p.getPosition(partial).add(0, p.getBbHeight() * .5, 0);
            var to = target.subtract(camera.position()).toVector3f();
            float dx, dy;
            if (to.dot(camera.forwardVector()) > .1f) {
                var point = mc.gameRenderer.projectPointToScreen(target);
                dx = (float) point.x * cx;
                dy = (float) -point.y * cy;
            } else {
                // behind the camera: point to the screen edge on the side to turn to
                dx = -to.dot(camera.leftVector());
                dy = -to.dot(camera.upVector());
                if (dx * dx + dy * dy < 1e-6f) dy = 1f;
                float far = 2f * (cx + cy) / (float) Math.hypot(dx, dy);
                dx *= far;
                dy *= far;
            }
            if (!Float.isFinite(dx) || !Float.isFinite(dy)) continue;
            // cut the line at the screen border, keeping its direction
            float k = Math.min(1f, Math.min(cx / Math.max(1e-3f, Math.abs(dx)), cy / Math.max(1e-3f, Math.abs(dy))));
            RenderUtils.line(ctx, cx, cy, cx + dx * k, cy + dy * k, color);
        }
    }
}
