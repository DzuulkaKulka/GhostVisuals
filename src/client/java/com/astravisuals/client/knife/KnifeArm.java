package com.astravisuals.client.knife;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws the vanilla player arm, with the player's own skin and sleeve, where the "arm" bone of the model is. */
final class KnifeArm {
	/** The numbers of src/arm.py: model pixels per skin pixel, how much longer the arm is, fist in front of the grip. */
	private static final float SKIN = 1.6F;
	private static final float LONG = 1.3F;
	private static final float LEAD = 2.1F;
	/** The second skin layer sticks out by a quarter of a pixel; the arm moves back by that much so it does not cut into the knife. */
	private static final float SLEEVE = 0.25F;

	private KnifeArm() {
	}

	/** @param knife model pixels to view, already mirrored for the left hand */
	static void submit(AbstractClientPlayer player, Matrix4f knife, float[] channels, SubmitNodeCollector collector, boolean leftHand, int light) {
		int bone = KnifeModel.index("arm");
		if (bone < 0 || player.isInvisible()) {
			return;
		}
		AvatarRenderer<AbstractClientPlayer> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
		PartPose rest = (leftHand ? renderer.getModel().leftArm : renderer.getModel().rightArm).getInitialPose();
		boolean slim = player.getSkin().model() == PlayerModelType.SLIM;
		float middle = (slim ? 0.5F : 1.0F) * (leftHand ? 1 : -1);      // the arm box is not centred on its shoulder
		float side = leftHand ? 1 : -1;
		float turn = leftHand ? -0.1F : 0.1F;                              // renderHand turns the arm by this much
		// part space (blocks, y down to the fist) to the arm bone (model pixels, y up to the shoulder, z away from the knife)
		Matrix4f box = new Matrix4f(knife).mul(KnifeModel.pose(channels)[bone])
			.translate(-side * middle * SKIN, (10 * LONG - LEAD) * SKIN, (2 + SLEEVE) * SKIN)
			.scale(16 * side * SKIN, -16 * LONG * SKIN, 16 * SKIN);
		Vector3f x = box.getColumn(0, new Vector3f()).normalize();
		Vector3f y = box.getColumn(1, new Vector3f()).normalize();
		Vector3f z = box.getColumn(2, new Vector3f()).normalize();
		PoseStack poseStack = new PoseStack();
		poseStack.last().pose().set(box).rotateZ(-turn).translate(-rest.x() / 16, -rest.y() / 16, -rest.z() / 16);
		poseStack.last().normal().set(new Matrix3f(x, y, z)).rotateZ(-turn);
		Identifier skin = player.getSkin().body().texturePath();
		if (leftHand) {
			renderer.renderLeftHand(poseStack, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
		} else {
			renderer.renderRightHand(poseStack, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
		}
	}
}
