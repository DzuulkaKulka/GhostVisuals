package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.HitboxColor;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(EntityRenderDispatcher.class)
public class HitboxColorMixin {
    @ModifyArgs(method = "renderServerSideHitbox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;FFFF)V"))
    private static void ghostvisuals$color(Args args) {
        int color = HitboxColor.vanilla(0xFF00FF00);
        args.set(4, (color >> 16 & 255) / 255f);
        args.set(5, (color >> 8 & 255) / 255f);
        args.set(6, (color & 255) / 255f);
    }
}
