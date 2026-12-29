package com.ghostvisuals.client.module.modules.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.joml.Vector4f;

/**
 * The colour of water from Ambience. The game bakes it into the world around you, so after a change the pieces
 * of the world that have water in them are put together again; the old ones stay on screen until then.
 */
public final class WaterColor {
    private static final int NONE = -1, WAIT = 4;

    /** Read by the threads that build the world. */
    private static volatile int now = NONE;
    private static int wanted = NONE, still;

    private WaterColor() {}

    public static int of(int original) {
        int rgb = now;
        return rgb == NONE ? original : original & 0xFF000000 | rgb;
    }

    /** Changes only when the picked colour has stayed the same for a moment, not at every step of a dragged slider. */
    public static void tick(Minecraft mc) {
        int picked = Sky.waterColor();
        if (picked != wanted) {
            wanted = picked;
            still = 0;
        }
        if (wanted == now || mc.level != null && ++still < WAIT) return;
        now = wanted;
        if (mc.level != null && mc.player != null) rebuild(mc);
    }

    private static void rebuild(Minecraft mc) {
        var level = mc.level;
        level.clearTintCaches();
        int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4, far = mc.options.getEffectiveRenderDistance() + 1;
        for (int x = cx - far; x <= cx + far; x++) {
            for (int z = cz - far; z <= cz + far; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    if (sections[i].hasOnlyAir() || !sections[i].maybeHas(WaterColor::wet)) continue;
                    int y = level.getSectionYFromSectionIndex(i);
                    level.setSectionRangeDirty(x, y, z, x, y, z);
                }
            }
        }
    }

    private static boolean wet(BlockState state) {
        return state.getFluidState().is(FluidTags.WATER) || state.is(Blocks.WATER_CAULDRON);
    }

    /** What you see with your head under water: the same colour, as dark as the game wants it. */
    static Vector4f fog(Vector4f original) {
        int rgb = now;
        if (rgb == NONE) return original;
        float light = (.3f + .5f * Math.max(original.x, Math.max(original.y, original.z))) / 255f;
        return new Vector4f((rgb >> 16 & 255) * light, (rgb >> 8 & 255) * light, (rgb & 255) * light, original.w);
    }
}
