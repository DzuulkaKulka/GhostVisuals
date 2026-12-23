package com.astravisuals.client.karambit;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Decides which animation the held knife plays. Time runs on client ticks, so it stops when the game is paused. */
public final class KnifeAnimator {
	private static final float BLEND_SECONDS = 0.09F;
	/** Poses that differ by more than this (degrees) are cut: a blend between them could pull the knife through the arm. */
	private static final float MAX_BLEND = 45.0F;
	/** In the inspect animation: before OUT the knife is on its way to the palm, from BACK on it only goes back to rest. */
	private static final float OUT = 0.30F;
	private static final float BACK = 1.58F;
	/** In the draw animation the knife turns on the open palm until this moment. */
	private static final float DRAWN = 0.52F;
	/** How far the knife is lifted off the palm while a cancelled turn ends, model pixels. */
	private static final float LIFT = 0.8F;
	private static long ticks;
	private static String current = "idle";
	private static double startedAt;
	private static double lastTime;
	private static boolean visible;
	private static float blend;
	private static boolean forced;
	/** Where in the animation the playback began, how long that pose is held first and how fast it goes on (negative: backwards). */
	private static float from;
	private static float hold;
	private static float speed = 1.0F;
	private static boolean cancelled;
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
		if (speed > 0 ? time < length : time > 0) {
			return;
		}
		if (current.equals("idle")) {
			startedAt += length * Math.floor(time / length);
		} else {
			startedAt = speed > 0 ? lastTime - (time - length) / speed : lastTime;
			current = "idle";
			blendFrom = null;
			normalSpeed();
		}
	}

	public static String sound() {
		return KnifeSounds.last;
	}

	public static String current() {
		return current;
	}

	private static void play(String name, float blendSeconds) {
		blendFrom = blendSeconds > 0 && shown != null ? shown.clone() : null;
		blend = blendSeconds;
		forced = false;
		current = name;
		startedAt = lastTime;
		normalSpeed();
		KnifeSounds.play(name);
	}

	private static void normalSpeed() {
		from = 0;
		hold = 0;
		speed = 1.0F;
		cancelled = false;
	}

	private static float elapsed() {
		return from + Math.max(0.0F, (float) (lastTime - startedAt) - hold) * speed;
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
	 * Stops the animation and brings the knife back to rest, by a way that does not lead through the arm.
	 * @return false when there was nothing to stop
	 */
	static boolean cancel() {
		if (current.equals("idle") || cancelled) {
			return false;
		}
		float time = elapsed();
		if (current.equals("draw") && time < DRAWN) {
			finishTurn();
		} else if (current.equals("draw")) {
			hurry(1.5F);
		} else if (!current.equals("inspect")) {        // the knife is behind the hand all the time: straight back
			leaveThrough("idle", 0, 1.0F, 0.18F);
		} else if (time < OUT) {
			hurry(-1.5F);
		} else if (time < BACK) {
			finishTurn();
		} else {
			hurry(1.5F);
		}
		return true;
	}

	/** From the palm: the turn is finished first, on the finger, as fast as it was going, then the knife goes back behind the hand. */
	private static void finishTurn() {
		float left = shown == null ? 0.0F : wrap(shown[KnifeModel.index("spin") * 6 + 2]);
		leaveThrough("inspect", BACK, 1.4F, 0.10F + left / 1400.0F);
	}

	/** Goes on with the same animation from where it is, at another speed. */
	private static void hurry(float newSpeed) {
		from = Math.clamp(elapsed(), 0.0F, KnifeModel.ANIMATIONS.get(current).length());
		startedAt = lastTime;
		hold = 0;
		speed = newSpeed;
		blendFrom = null;
		cancelled = true;
		KnifeSounds.stop();
	}

	/** Moves from the shown pose to one moment of an animation and plays the rest of it from there. */
	private static void leaveThrough(String name, float time, float newSpeed, float blendSeconds) {
		KnifeSounds.stop();
		blendFrom = shown == null ? null : shown.clone();
		blend = blendSeconds;
		forced = true;
		current = name;
		startedAt = lastTime;
		from = time;
		hold = blendSeconds;
		speed = newSpeed;
		cancelled = !name.equals("idle");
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
		if (blendFrom != null && !forced && !blendable(blendFrom, pose)) {
			blendFrom = null;
		}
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

	private static boolean blendable(float[] from, float[] to) {
		int spin = KnifeModel.index("spin") * 6 + 2;
		float turn = wrap(from[spin] - to[spin]);
		return Math.min(turn, 360 - turn) < MAX_BLEND && angle(from, to, 0) < MAX_BLEND && angle(from, to, KnifeModel.index("arm") * 6) < MAX_BLEND;
	}

	/** 0..360 */
	private static float wrap(float degrees) {
		return (degrees % 360 + 360) % 360;
	}

	private static double angle(float[] from, float[] to, int bone) {
		float angle = rotation(from, bone).difference(rotation(to, bone), new Quaternionf()).normalize().angle();
		return Math.toDegrees(Math.min(angle, 2 * Math.PI - angle));
	}

	/** Knife and arm take the shortest way; the turn on the finger goes on in its own direction (down in degrees) to the next full turn. */
	private static void mix(float[] from, float[] to, float a) {
		int arm = KnifeModel.index("arm") * 6;
		int spin = KnifeModel.index("spin") * 6 + 2;
		float turn = wrap(from[spin] - to[spin]);
		if (!forced && turn > 180) {
			turn -= 360;
		}
		to[spin] += turn * (1 - a);
		for (int bone : new int[] {0, arm}) {
			for (int k = bone + 3; k < bone + 6; k++) {
				to[k] = from[k] + (to[k] - from[k]) * a;
			}
			store(rotation(from, bone).slerp(rotation(to, bone), a), to, bone);
		}
		if (forced && current.equals("inspect")) {      // the palm looks along x: a bit of air between it and the knife
			Vector3f air = rotation(to, arm).transform(new Vector3f(LIFT * (float) Math.sin(Math.PI * a), 0, 0));
			to[3] += air.x;
			to[4] += air.y;
			to[5] += air.z;
		}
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

	static float[] still() {
		float[] pose = new float[KnifeModel.channels];
		KnifeModel.ANIMATIONS.get("idle").sample(0, pose);
		return pose;
	}
}
