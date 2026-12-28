package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.emote.Bendable;
import com.ghostvisuals.client.emote.BentLimb;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

/** Elbows and knees for the dances; a limb that is not bent is drawn by the game as always. */
@Mixin(ModelPart.class)
public class BendMixin implements Bendable {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Shadow @Final private Map<String, ModelPart> children;
    @Unique private float ghostvisuals$bent, ghostvisuals$joint;

    @Override
    public void ghostvisuals$bend(float angle, float joint) {
        ghostvisuals$bent = angle;
        ghostvisuals$joint = joint;
        // sleeves and trousers bend with the limb under them
        for (ModelPart child : children.values()) ((Bendable) (Object) child).ghostvisuals$bend(angle, joint);
    }

    @Override
    public float ghostvisuals$bent() {
        return ghostvisuals$bent;
    }

    @Override
    public float ghostvisuals$joint() {
        return ghostvisuals$joint;
    }

    @Inject(method = "loadPose", at = @At("HEAD"))
    private void ghostvisuals$straighten(CallbackInfo ci) {
        if (ghostvisuals$bent != 0) ghostvisuals$bend(0, 0);
    }

    //#if 1.21.4
    //$ @Inject(method = "copyFrom", at = @At("TAIL"))
    //$ private void ghostvisuals$bendLike(ModelPart other, CallbackInfo ci) {
    //$     Bendable from = (Bendable) (Object) other;
    //$     if (from.ghostvisuals$bent() != ghostvisuals$bent) ghostvisuals$bend(from.ghostvisuals$bent(), from.ghostvisuals$joint());
    //$ }
    //#endif

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$drawBent(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if (Math.abs(ghostvisuals$bent) < .01f) return;
        BentLimb.draw(cubes, ghostvisuals$bent, ghostvisuals$joint, pose, out, light, overlay, color);
        ci.cancel();
    }
}
