package com.astravisuals.client.m9;

import com.astravisuals.client.mixin.SpecialModelRenderersAccessor;
import net.minecraft.resources.Identifier;

/** What the client's knife hooks need from the M9 Bayonet package. Visual only. */
public final class M9 {
    private M9() {}

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("m9", path);
    }

    public static void load() {
        KnifeModel.load();
        SpecialModelRenderersAccessor.butterfly$idMapper().put(id("knife"), KnifeSpecialRenderer.Unbaked.MAP_CODEC);
    }

    public static void tick() {
        KnifeAnimator.tick();
    }

    public static void attackLight() {
        KnifeAnimator.attackLight();
    }

    public static void attackHeavy() {
        if (!KnifeAnimator.stabbing()) {
            KnifeAnimator.attackHeavy();
        }
    }
}
