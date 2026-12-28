package com.ghostvisuals.client.m9;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Decides which animation the held knife plays. Time runs on client ticks, so it stops when the game is paused. */
public final class KnifeAnimator {
	private static final float BLEND_SECONDS = 0.09F;
	/** Added for every degree the wrist has to turn, so that an attack out of another animation is quick but never a jump. */
	private static final float BLEND_PER_DEGREE = 0.0008F;
	private static final float CANCEL_SECONDS = 0.16F;
	/** How fast the knife finishes its turn on the finger when it is cancelled, degrees per second. */
	private static final float CANCEL_SPIN = 1400.0F;
	private static long ticks;
	private static String current = "idle";
	private static double startedAt;
	private static double lastTime;
	private static boolean visible;
	private static float blend;
	private static boolean cancelling;
	private static float[] shown;
	private static float[] blendFrom;

	private KnifeAnimator() {
	}

	static void tick() {
		ticks++;
		if (visible) {      // in third person no frames are asked for, but attacks still have to end
			lastTime = Math.max(lastTime, ticks / 20.0);
			finish();
		}
	}

	/** Goes back to idle when the current animation is over. */
	private static void finish() {
		float length = KnifeModel.ANIMATIONS.get(current).length();
		float time = elapsed();
		if (time < length) {
			return;
		}
		if (current.equals("idle")) {
			startedAt += length * Math.floor(time / length);
		} else {
			startedAt = lastTime - (time - length);
			current = "idle";
			blendFrom = null;
		}
	}

	public static String sound() {
		return KnifeSounds.last;
	}

	public static String current() {
		return current;
	}

	private static void play(String name, float blendSeconds) {
		blendTo(name, blendSeconds, false);
		KnifeSounds.play(name);
	}

	/** Starts an animation; the shown pose turns into it over a moment that is longer the further the wrist has to turn. */
	private static void blendTo(String name, float blendSeconds, boolean cancel) {
		blendFrom = blendSeconds > 0 && shown != null ? shown.clone() : null;
		blend = blendSeconds;
		cancelling = cancel;
		if (blendFrom != null) {
			float[] first = new float[KnifeModel.channels];
			KnifeModel.ANIMATIONS.get(name).sample(0, first);
			blend += wristTurn(blendFrom, first) * BLEND_PER_DEGREE;
			if (cancel) {
				blend += Math.max(0.0F, turnLeft(blendFrom, first)) / CANCEL_SPIN;
			}
		}
		current = name;
		startedAt = lastTime;
	}

	private static float wristTurn(float[] from, float[] to) {
		int arm = KnifeModel.index("arm") * 6;
		float angle = rotation(from, arm).difference(rotation(to, arm), new Quaternionf()).normalize().angle();
		return (float) Math.toDegrees(Math.min(angle, 2 * Math.PI - angle));
	}

	private static float elapsed() {
		return (float) (lastTime - startedAt);
	}

	static void inspect() {
		if (current.equals("idle") || current.startsWith("attack") && elapsed() > 0.4F) {
			play("inspect", BLEND_SECONDS);
		}
	}

	static void attackLight() {
		if (!(current.equals("attack_light") && elapsed() < 0.2F) && !(current.equals("attack_heavy") && elapsed() < 0.6F)) {
			play("attack_light", BLEND_SECONDS);
		}
	}

	static void attackHeavy() {
		play("attack_heavy", BLEND_SECONDS);
	}

	static boolean stabbing() {
		return current.equals("attack_heavy") && elapsed() < 1.0F;
	}

	/**
	 * Stops the animation: from whatever pose it is in, the arms go straight back to rest while the knife finishes its turn on the finger.
	 * @return false when there was nothing to stop
	 */
	static boolean cancel() {
		if (current.equals("idle")) {
			return false;
		}
		KnifeSounds.stop();
		blendTo("idle", CANCEL_SECONDS, true);
		return true;
	}

	static void hidden() {
		if (visible) {
			KnifeSounds.stop();
		}
		visible = false;
	}

	/** Called every frame the knife is in the main hand; returns the pose to draw. */
	static float[] frame(float partialTick) {
		lastTime = (ticks + partialTick) / 20.0;
		if (!visible) {
			visible = true;
			play("draw", 0);
		}
		finish();
		float[] pose = new float[KnifeModel.channels];
		KnifeModel.ANIMATIONS.get(current).sample(elapsed(), pose);
		if (blendFrom != null) {
			float a = Math.clamp((float) (lastTime - startedAt) / blend, 0.0F, 1.0F);
			a = a * a * (3 - 2 * a);
			mix(blendFrom, pose, a);
			if (a >= 1.0F) {
				blendFrom = null;
			}
		}
		shown = pose;
		return pose;
	}

	/** 0..360 */
	private static float wrap(float degrees) {
		return (degrees % 360 + 360) % 360;
	}

	/**
	 * The arm takes the shortest way. The knife goes with it, only its place in the hand is blended. First it finishes its turn on the
	 * open hand, in its own direction (down in degrees) when an animation is cancelled, otherwise the short way. Only then, or at once when there is nothing to turn, does the hand close
	 * around the grip: it goes along the palm to its place and then in, so the blade and the guard never pass through the arm.
	 */
	private static void mix(float[] from, float[] to, float a) {
		int arm = KnifeModel.index("arm") * 6;
		int spin = KnifeModel.index("spin") * 6 + 2;
		float turn = turnLeft(from, to);
		to[spin] += turn * (1 - Math.min(1.0F, a / 0.7F));
		float wait = 0.6F * Math.min(1.0F, Math.abs(turn) / 45.0F);      // nothing left to turn: the hand closes all the way through, not at the end
		float close = Math.max(0.0F, (a - wait) / (1 - wait));
		Matrix4f inHand0 = matrix(from, arm).invert().mul(matrix(from, 0));
		Matrix4f inHand1 = matrix(to, arm).invert().mul(matrix(to, 0));
		blend(from, to, arm, a);
		Vector3f start = inHand0.getTranslation(new Vector3f());
		Vector3f place = start.lerp(inHand1.getTranslation(new Vector3f()), Math.min(1.0F, 2 * close), new Vector3f());
		place.x = start.x + (inHand1.m30() - start.x) * Math.max(0.0F, 2 * close - 1);
		Quaternionf hold = inHand0.getNormalizedRotation(new Quaternionf()).slerp(inHand1.getNormalizedRotation(new Quaternionf()), a);
		Matrix4f knife = matrix(to, arm).mul(new Matrix4f().translationRotate(place, hold));
		store(knife.getNormalizedRotation(new Quaternionf()), to, 0);
		float[] pivot = KnifeModel.bones[0].pivot();
		Vector3f p = knife.getTranslation(new Vector3f());
		to[3] = p.x - pivot[0];
		to[4] = p.y - pivot[1];
		to[5] = p.z - pivot[2];
	}

	/** Degrees the knife still has to turn on the finger. A cancelled turn is finished in its own direction, unless it is only a little past the end. */
	private static float turnLeft(float[] from, float[] to) {
		int spin = KnifeModel.index("spin") * 6 + 2;
		float turn = wrap(from[spin] - to[spin]);
		return turn > (cancelling ? 330 : 180) ? turn - 360 : turn;
	}

	private static void blend(float[] from, float[] to, int i, float a) {
		for (int k = i + 3; k < i + 6; k++) {
			to[k] = from[k] + (to[k] - from[k]) * a;
		}
		store(rotation(from, i).slerp(rotation(to, i), a), to, i);
	}

	/** Where the pivot of a root bone is and how the bone is turned, model pixels. */
	private static Matrix4f matrix(float[] pose, int i) {
		float[] pivot = KnifeModel.bones[i / 6].pivot();
		return new Matrix4f().translationRotate(pivot[0] + pose[i + 3], pivot[1] + pose[i + 4], pivot[2] + pose[i + 5], rotation(pose, i));
	}

	private static Quaternionf rotation(float[] pose, int i) {
		float d = (float) (Math.PI / 180.0);
		return new Quaternionf().rotationZYX(pose[i + 2] * d, pose[i + 1] * d, pose[i] * d);
	}

	private static void store(Quaternionf q, float[] pose, int i) {
		Vector3f e = q.getEulerAnglesZYX(new Vector3f());
		pose[i] = (float) Math.toDegrees(e.x);
		pose[i + 1] = (float) Math.toDegrees(e.y);
		pose[i + 2] = (float) Math.toDegrees(e.z);
	}

	/** Knife held at rest in first person, without moving: for the other hand. */
	static float[] rest() {
		float[] pose = new float[KnifeModel.channels];
		KnifeModel.ANIMATIONS.get("idle").sample(0, pose);
		return pose;
	}

	/** The knife as it was modelled, for the inventory, the ground and third person; the idle pose is turned relative to that. */
	static float[] still() {
		return new float[KnifeModel.channels];
	}
}
