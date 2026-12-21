package com.astravisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** Target selection and camera projection for the Enemy HUD. */
final class EnemyAnchor {
    private EnemyAnchor() {}

    static Player nearest(Minecraft mc, double range) {
        if (mc.level == null || mc.player == null) return null;
        Player best = null;
        double limit = range * range;
        for (Player p : mc.level.players()) {
            if (p == mc.player || com.astravisuals.client.module.modules.visuals.KillEffects.isBody(p) || p.isSpectator() || !p.isAlive() || p.isInvisibleTo(mc.player)) continue;
            double distance = mc.player.distanceToSqr(p);
            if (distance > limit || !mc.player.hasLineOfSight(p)) continue;
            best = p;
            limit = distance;
        }
        return best;
    }

    static float[] project(Player target, int width, int height, float panelWidth, float panelHeight) {
        if (target == null || target.isRemoved()) return null;
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.mainCamera();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var chest = target.getPosition(partial).add(0, target.getBbHeight() * .62, 0);
        var delta = chest.subtract(camera.position());
        if (camera.forwardVector().dot(delta.toVector3f()) <= .05f) return null;
        var point = mc.gameRenderer.projectPointToScreen(chest);
        if (!(Math.abs(point.x) <= 1 && Math.abs(point.y) <= 1)) return null;
        return new float[] { (float)((1 + point.x) * width - panelWidth) * .5f,
                             (float)((1 - point.y) * height - panelHeight) * .5f };
    }
}
