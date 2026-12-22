package com.astravisuals.client.knife;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The open knife everywhere except first person: inventory, other players, item frames, dropped items. */
public final class KnifeSpecialRenderer implements SpecialModelRenderer<KnifeStyle> {
	/** The game keeps finished inventory icons and draws them again when this value changes. */
	@Override
	public KnifeStyle extractArgument(ItemStack stack) {
		return ButterflyModule.style();
	}

	@Override
	public void submit(KnifeStyle style, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outlineColor) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.scale(1 / 16.0F, 1 / 16.0F, 1 / 16.0F);
		KnifeRenderer.submitModel(poseStack, collector, style == null ? KnifeStyle.DEFAULT : style, KnifeAnimator.still(), false, false, light, overlay, foil);
		poseStack.popPose();
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		for (KnifeModel.Bone bone : KnifeModel.bones) {
			float[] v = bone.vertices();
			for (int i = 0; i < v.length; i += 8) {
				output.accept(new Vector3f(v[i] / 16 + 0.5F, v[i + 1] / 16 + 0.5F, v[i + 2] / 16 + 0.5F));
			}
		}
	}

	public record Unbaked() implements SpecialModelRenderer.Unbaked<KnifeStyle> {
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public KnifeSpecialRenderer bake(SpecialModelRenderer.BakingContext context) {
			return new KnifeSpecialRenderer();
		}
	}
}
