package com.astravisuals.client.karambit;

import com.astravisuals.client.mixin.SpecialModelRenderersAccessor;
import net.minecraft.resources.Identifier;

/** What the client's knife hooks need from the karambit package. Visual only. */
public final class Karambit {
    private Karambit() {}

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("szpon", path);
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
