package com.astravisuals.client.karambit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class KnifeRenderer {
	private KnifeRenderer() {
	}

	static void submit(AbstractClientPlayer player, PoseStack poseStack, SubmitNodeCollector collector, float[] channels, boolean leftHand, boolean otherHand, float drop, int light, boolean foil) {
		Matrix4f view = view(poseStack, leftHand, drop);
		KnifeArm.submit(player, view, channels, collector, leftHand, otherHand, light);
		poseStack.pushPose();
		poseStack.last().pose().set(view);
		submitModel(poseStack, collector, SzponModule.style(), channels, leftHand, true, light, OverlayTexture.NO_OVERLAY, foil);
		poseStack.popPose();
	}

	private static Matrix4f view(PoseStack poseStack, boolean leftHand, float drop) {
		return new Matrix4f(poseStack.last().pose()).translate(0.0F, -0.6F * drop, 0.0F).scale(leftHand ? -1.0F : 1.0F, 1.0F, 1.0F).mul(KnifeModel.FIRST_PERSON);
	}

	/** Draws in model pixels. */
	static void submitModel(PoseStack poseStack, SubmitNodeCollector collector, KnifeStyle style, float[] channels, boolean mirrored, boolean firstPerson, int light, int overlay, boolean foil) {
		Matrix4f[] bones = KnifeModel.pose(channels);
		collector.submitCustomGeometry(poseStack, RenderTypes.itemCutout(style.texture), (pose, buffer) -> draw(pose, buffer, bones, mirrored, firstPerson, light, overlay));
		if (foil) {
			collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityGlint(), (pose, buffer) -> draw(pose, buffer, bones, mirrored, firstPerson, light, overlay));
		}
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer buffer, Matrix4f[] bones, boolean mirrored, boolean firstPerson, int light, int overlay) {
		Matrix4f m = new Matrix4f();
		Vector3f p = new Vector3f();
		Vector3f n = new Vector3f();
		for (int b = 0; b < bones.length; b++) {
			m.set(pose.pose()).mul(bones[b]);
			if (mirrored) {
				m.scale(1.0F, 1.0F, -1.0F);   // the knife is symmetric front to back, so this undoes the mirroring of the faces
			}
			float[] v = KnifeModel.bones[b].vertices();
			for (int i = 0; i < v.length; i += 8) {
				m.transformPosition(v[i], v[i + 1], v[i + 2], p);
				m.transformDirection(v[i + 5], v[i + 6], v[i + 7], n).normalize();
				if (firstPerson && i % 32 == 0 && n.dot(p) > 0.0F) {   // the camera is at the origin: skip quads that face away
					i += 24;
					continue;
				}
				buffer.addVertex(p.x, p.y, p.z, -1, v[i + 3], v[i + 4], overlay, light, n.x, n.y, n.z);
			}
		}
	}
}
