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

/**
 * Draws the vanilla player arm, with the player's own skin and sleeve, at the "arm" bone of the model, in its vanilla size,
 * except that a slim arm is drawn as wide as a normal one. At rest the
 * knife is behind the hand; in the animations the palm turns to the viewer and the whole knife lies in front of it. All of that is in
 * the keys of the bone, which also keep the knife out of the arm. Wide and slim arms have the fist in the same place.
 */
final class KnifeArm {
	/** Centre of the fist in the pixels of the right arm part, FIST of src/arm.py. The left arm is its mirror image. */
	private static final float FIST_X = -1.0F;
	private static final float FIST_Y = 8.0F;
	/** Palm side of the sleeve, in the same pixels. A slim arm grows away from it, so the knife stays where it was in the hand. */
	private static final float PALM_X = 1.25F;
	/** Width of a normal arm by width of a slim one, both with the sleeve. */
	private static final float SLIM_WIDTH = 4.5F / 3.5F;
	/** AvatarRenderer.renderHand turns the arm by this much on its own. */
	private static final float VANILLA_TURN = 0.1F;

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
		float[] pivot = KnifeModel.bones[bone].pivot();
		float skinPixel = 1.0F / 16.0F / KnifeModel.FIRST_PERSON.getScale(new Vector3f()).x;   // in model pixels: the arm has its vanilla size
		Matrix4f part = new Matrix4f(knife).mul(KnifeModel.pose(channels)[bone])
			.translate(pivot[0], pivot[1], pivot[2]).scale(skinPixel).translate(-FIST_X, -FIST_Y, 0);
		if (player.getSkin().model() == PlayerModelType.SLIM) {
			part.translate(PALM_X, 0, 0).scale(SLIM_WIDTH, 1, 1).translate(-PALM_X, 0, 0);
		}
		float turn = VANILLA_TURN;
		if (leftHand) {      // the view is mirrored and the left arm is modelled as a mirror image: together that is no mirroring at all
			part.scale(-1, 1, 1);
			turn = -turn;
		}
		part.scale(16);      // the game measures parts in blocks
		PoseStack poseStack = new PoseStack();
		poseStack.last().pose().set(part).rotateZ(-turn).translate(-rest.x() / 16, -rest.y() / 16, -rest.z() / 16);
		Matrix4f pose = poseStack.last().pose();
		Vector3f x = pose.getColumn(0, new Vector3f()).normalize();
		Vector3f y = pose.getColumn(1, new Vector3f()).normalize();
		Vector3f z = pose.getColumn(2, new Vector3f()).normalize();
		poseStack.last().normal().set(new Matrix3f(x, y, z));
		Identifier skin = player.getSkin().body().texturePath();
		if (leftHand) {
			renderer.renderLeftHand(poseStack, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
		} else {
			renderer.renderRightHand(poseStack, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
		}
	}
}
