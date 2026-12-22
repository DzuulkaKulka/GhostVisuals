package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.PlayerMarks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SubmitNodeCollection.class)
public class PlayerMarkSubmitMixin {

    @Inject(method = "submitModel", at = @At("TAIL"))
    private <S> void astravisuals$mark(Model<? super S> model, S state, PoseStack pose, RenderType type, int light,
                                       int overlay, int color, TextureAtlasSprite sprite, int outline,
                                       ModelFeatureRenderer.CrumblingOverlay crumbling, CallbackInfo ci) {
        RenderType mark = PlayerMarks.markFor(type);
        if (mark != null) {
            ((SubmitNodeCollection) (Object) this).submitModel(model, state, pose, mark, light, overlay, -1,
                    sprite, 0, null);
        }
    }
}
