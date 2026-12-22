package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.HitboxColor;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EntityHitboxDebugRenderer.class)
public class HitboxColorMixin {
    @ModifyArg(method = "showHitboxes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gizmos/GizmoStyle;stroke(I)Lnet/minecraft/gizmos/GizmoStyle;"))
    private int ghostvisuals$color(int original) {
        return HitboxColor.vanilla(original);
    }
}
