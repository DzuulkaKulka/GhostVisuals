package com.astravisuals.client.mixin;

import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The game draws capes as solid, so see-through pixels come out black. Our own capes are drawn
 * with cut-outs instead, which lets a scarf-shaped one stay a scarf.
 */
@Mixin(CapeLayer.class)
public class CapeCutoutMixin {

    @Redirect(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entitySolid(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType astravisuals$seeThrough(Identifier texture) {
        return texture.getNamespace().equals("astravisuals") ? RenderTypes.entityCutout(texture) : RenderTypes.entitySolid(texture);
    }
}
