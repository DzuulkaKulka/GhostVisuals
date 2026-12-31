package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.HitTint;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public class HitTintStateMixin implements HitTint.State {
    @Unique
    private int ghost$hitTint = -1;

    @Override
    public int ghost$hitTint() {
        return ghost$hitTint;
    }

    @Override
    public void ghost$hitTint(int coords) {
        ghost$hitTint = coords;
    }
}
