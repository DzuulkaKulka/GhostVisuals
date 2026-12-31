package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.HitTint;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game never tints armour, so a target in full armour would hardly change colour. */
@Mixin(EquipmentLayerRenderer.class)
public class HitTintArmorMixin {
    //#if 26.2 1.21.11
    private static final String LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
            + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";
    private static final String ARMOR = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorCutoutNoCull("
            + "Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;";
    //#else
    //$ private static final String LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
    //$         + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/world/item/ItemStack;"
    //$         + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/resources/ResourceLocation;)V";
    //$ private static final String ARMOR = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull("
    //$         + "Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;";
    //#endif

    @WrapOperation(method = LAYERS, at = @At(value = "INVOKE", target = ARMOR))
    private RenderType ghostvisuals$tinted(Identifier texture, Operation<RenderType> original) {
        if (HitTint.current < 0) return original.call(texture);
        //#if 26.2
        return RenderTypes.entityCutoutZOffset(texture);
        //#else
        //$ return RenderTypes.entityCutoutNoCullZOffset(texture);
        //#endif
    }

    @ModifyExpressionValue(method = LAYERS, at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lnet/minecraft/client/renderer/texture/OverlayTexture;NO_OVERLAY:I"))
    private int ghostvisuals$tint(int none) {
        return HitTint.current < 0 ? none : HitTint.current;
    }
}
