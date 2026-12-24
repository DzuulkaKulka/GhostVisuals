package com.astravisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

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

    /**
     * The player on the screen, in GUI units: the box around the whole model, its middle, chest height, and the
     * rectangle of the name above the head ({left, top, right, bottom}, or null).
     */
    record Body(float left, float top, float right, float bottom, float chestY, float distance, float[] tag) {
        float x() { return (left + right) / 2; }
        float y() { return (top + bottom) / 2; }
    }

    /** Degrees between the middle of the view and the player's chest. */
    static double angle(Player target) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.mainCamera();
        var to = chest(mc, target).subtract(camera.position()).toVector3f();
        return to.lengthSquared() < 1e-6f ? 0 : Math.toDegrees(camera.forwardVector().angle(to));
    }

    private static Vec3 chest(Minecraft mc, Player target) {
        return target.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0, target.getBbHeight() * .62, 0);
    }

    /** @return null when no part of the player is on the screen */
    static Body body(Player target, int width, int height) {
        if (target == null || target.isRemoved()) return null;
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.mainCamera();
        var forward = camera.forwardVector();
        Vec3 chest = chest(mc, target);
        Vec3 feet = chest.subtract(0, target.getBbHeight() * .62, 0);
        // the model with its arms is about 0.9 blocks wide, seen from any side
        var side = forward.cross(0, 1, 0, new org.joml.Vector3f());
        if (side.lengthSquared() < .00001f) side.set(1, 0, 0);
        side.normalize().mul(.45f * target.getBbWidth() / .6f);
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (int i = 0; i < 6; i++) {
            float s = i % 2 == 0 ? 1 : -1;
            Vec3 at = (i < 2 ? feet : i < 4 ? chest : feet.add(0, target.getBbHeight(), 0)).add(side.x * s, 0, side.z * s);
            if (depth(camera, at) < .1f) continue;
            var p = mc.gameRenderer.projectPointToScreen(at);
            float x = (float) (1 + p.x) * width / 2, y = (float) (1 - p.y) * height / 2;
            if (!Float.isFinite(x) || !Float.isFinite(y)) continue;
            left = Math.min(left, x); right = Math.max(right, x);
            top = Math.min(top, y); bottom = Math.max(bottom, y);
        }
        if (left > right || right <= 0 || left >= width || bottom <= 0 || top >= height) return null;
        left = Math.clamp(left, 0f, width); right = Math.clamp(right, 0f, width);
        top = Math.clamp(top, 0f, height); bottom = Math.clamp(bottom, 0f, height);
        float chestY = (top + bottom) / 2;
        if (depth(camera, chest) > .1f) {
            chestY = (float) (1 - mc.gameRenderer.projectPointToScreen(chest).y) * height / 2;
            if (!Float.isFinite(chestY)) chestY = (top + bottom) / 2;
        }
        return new Body(left, top, right, bottom, Math.clamp(chestY, top, bottom),
                (float) camera.position().distanceTo(chest), tag(mc, camera, target, feet, width, height));
    }

    private static float depth(net.minecraft.client.Camera camera, Vec3 at) {
        return camera.forwardVector().dot(at.subtract(camera.position()).toVector3f());
    }

    private static float[] tag(Minecraft mc, net.minecraft.client.Camera camera, Player target, Vec3 feet, int width, int height) {
        Vec3 at = feet.add(0, target.getBbHeight() + .5, 0);
        if (depth(camera, at) < .3f) return null;
        var up = camera.upVector();
        var middle = mc.gameRenderer.projectPointToScreen(at);
        var above = mc.gameRenderer.projectPointToScreen(at.add(up.x(), up.y(), up.z()));
        // a name is drawn at 1/40 block per text pixel
        float unit = (float) Math.abs(above.y - middle.y) * height / 2 / 40;
        float x = (float) (1 + middle.x) * width / 2, y = (float) (1 - middle.y) * height / 2;
        if (!Float.isFinite(unit + x + y)) return null;
        float half = (mc.font.width(target.getDisplayName()) / 2f + 2) * unit;
        return new float[] { x - half, y - 2 * unit, x + half, y + 10 * unit };
    }
}
