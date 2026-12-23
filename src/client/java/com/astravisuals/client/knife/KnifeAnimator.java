package com.astravisuals.client.knife;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Decides which animation the held knife plays. Time runs on client ticks, so it stops when the game is paused. */
public final class KnifeAnimator {
	private static final float BLEND_SECONDS = 0.09F;
	/** Poses that differ by more than this (degrees) are cut: a blend between them could pull the knife through the arm. */
	private static final float MAX_BLEND = 40.0F;
	/** The moment of the open animation in which the knife is open and still lies on the palm. */
	private static final float OPENED = 0.52F;
	/** How far the knife is lifted off the palm while a cancelled animation turns into the way back, model pixels. */
	private static final float LIFT = 1.6F;
	private static long ticks;
	private static String current = "idle";
	private static double startedAt;
	private static double lastTime;
	private static boolean visible;
	private static boolean closed;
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
		if (speed > 0 ? time < length || current.equals("close") : time > 0) {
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

	private static void play(String name, double now, float blendSeconds) {
		blendFrom = blendSeconds > 0 && shown != null ? shown.clone() : null;
		blend = blendSeconds;
		forced = false;
		current = name;
		startedAt = now;
		normalSpeed();
		KnifeSounds.play(name);
	}

	private static void normalSpeed() {
		from = 0;
		hold = 0;
		speed = 1.0F;
		cancelled = false;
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

	/**
	 * Stops the animation and brings the knife back to rest, by a way that does not lead through the arm.
	 * @return false when there was nothing to stop
	 */
	static boolean cancel() {
		if (current.equals("idle") || cancelled) {
			return false;
		}
		float time = elapsed();
		switch (current) {
			case "inspect" -> {
				if (time < 0.36F) {
					hurry(-1.5F);                // still on the way out: the same way back
				} else if (time < 3.90F) {
					leaveThrough("open", OPENED, 1.3F, 0.14F);
				} else {
					hurry(1.6F);                 // already on the way back
				}
			}
			case "draw", "open" -> {
				if (time < OPENED) {
					leaveThrough("open", OPENED, 1.3F, 0.14F);
				} else {
					hurry(1.5F);
				}
			}
			case "close" -> {
				closed = false;
				if (time < 0.24F) {
					hurry(-1.5F);
				} else {
					leaveThrough("open", OPENED, 1.3F, 0.16F);
				}
			}
			case "attack_heavy" -> {
				if (time < 0.60F) {
					leaveThrough("idle", 0, 1.0F, 0.18F);
				} else {
					hurry(1.6F);
				}
			}
			default -> leaveThrough("idle", 0, 1.0F, 0.18F);
		}
		return true;
	}

	private static float elapsed() {
		return from + Math.max(0.0F, (float) (lastTime - startedAt) - hold) * speed;
	}

	private static boolean busyOpening() {
		return current.equals("draw") && elapsed() < 0.6F || current.equals("open") && elapsed() < 0.5F;
	}

	static void inspect() {
		if (closed) {
			toggle();
		} else if (current.equals("idle") || current.startsWith("attack") && elapsed() > 0.4F) {
			play("inspect", lastTime, BLEND_SECONDS);
		}
	}

	static void toggle() {
		if (closed) {
			if (elapsed() > 0.8F) {
				closed = false;
				play("open", lastTime, BLEND_SECONDS);
			}
		} else if (!busyOpening()) {
			closed = true;
			play("close", lastTime, BLEND_SECONDS);
		}
	}

	/** @return false when the knife is closed: the click opens it instead of attacking */
	static boolean attackLight() {
		if (closed) {
			toggle();
			return false;
		}
		if (!(current.equals("attack_light") && elapsed() < 0.2F) && !(current.equals("attack_heavy") && elapsed() < 0.6F)) {
			play("attack_light", lastTime, BLEND_SECONDS);
		}
		return true;
	}

	static boolean attackHeavy() {
		if (closed) {
			toggle();
			return false;
		}
		play("attack_heavy", lastTime, BLEND_SECONDS);
		return true;
	}

	static boolean stabbing() {
		return !closed && current.equals("attack_heavy") && elapsed() < 1.2F;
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
			closed = false;
			play("draw", lastTime, 0);
		}
		finish();
		KnifeModel.Animation animation = KnifeModel.ANIMATIONS.get(current);
		float time = elapsed();
		float[] pose = new float[KnifeModel.channels];
		animation.sample(time, pose);
		if (blendFrom != null && !forced && !blendable(blendFrom, pose)) {
			blendFrom = null;
		}
		if (blendFrom != null) {
			float a = Math.clamp((float) (lastTime - startedAt) / blend, 0.0F, 1.0F);
			a = a * a * (3 - 2 * a);
			blendHold(blendFrom, pose, a, forced && !current.equals("idle") ? LIFT * (float) Math.sin(Math.PI * a) : 0.0F);
			for (int i = 6; i < pose.length; i += 6) {
				if (i == KnifeModel.index("arm") * 6) {
					continue;
				}
				for (int k = i; k < i + 6; k++) {   // hinges must not pass their stops, so they blend by angle
					pose[k] = blendFrom[k] + (pose[k] - blendFrom[k]) * a;
				}
			}
			if (a >= 1.0F) {
				blendFrom = null;
			}
		}
		shown = pose;
		return pose;
	}

	/** Is the knife held the same way in both poses: same side of the hand, hinges about as far open? */
	private static boolean blendable(float[] from, float[] to) {
		int arm = KnifeModel.index("arm") * 6;
		for (int i = 6; i < to.length; i += 6) {
			for (int k = i; i != arm && k < i + 3; k++) {
				if (Math.abs(from[k] - to[k]) > MAX_BLEND) {
					return false;
				}
			}
		}
		float angle = rotation(from, arm).difference(rotation(to, arm), new Quaternionf()).normalize().angle();
		return Math.toDegrees(Math.min(angle, 2 * Math.PI - angle)) < MAX_BLEND;
	}

	/** The handle and the fist go straight from one place to the other; the knife and the forearm each take the shortest turn around them. */
	private static void blendHold(float[] from, float[] to, float a, float lift) {
		int arm = KnifeModel.index("arm") * 6;
		float[] pivot = KnifeModel.bones[arm / 6].pivot();
		Vector3f grip = new Vector3f(pivot[0], pivot[1], pivot[2]);
		Quaternionf knife0 = rotation(from, 0);
		Quaternionf knife1 = rotation(to, 0);
		Quaternionf arm0 = knife0.mul(rotation(from, arm), new Quaternionf());
		Quaternionf arm1 = knife1.mul(rotation(to, arm), new Quaternionf());
		Vector3f handle0 = knife0.transform(grip, new Vector3f()).add(from[3], from[4], from[5]);
		Vector3f handle = knife1.transform(grip, new Vector3f()).add(to[3], to[4], to[5]);
		Vector3f fist0 = knife0.transform(new Vector3f(from[arm + 3], from[arm + 4], from[arm + 5])).add(handle0);
		Vector3f fist = knife1.transform(new Vector3f(to[arm + 3], to[arm + 4], to[arm + 5])).add(handle);
		fist0.lerp(fist, a, fist);
		handle0.lerp(handle, a, handle);
		Quaternionf knife = knife0.slerp(knife1, a, new Quaternionf());
		Quaternionf forearm = arm0.slerp(arm1, a, new Quaternionf());
		handle.add(forearm.transform(new Vector3f(lift, 0, 0)));      // the palm looks along x: a bit of air between it and the knife
		Vector3f offset = knife.transformInverse(fist.sub(handle));
		to[arm + 3] = offset.x;
		to[arm + 4] = offset.y;
		to[arm + 5] = offset.z;
		Vector3f moved = handle.sub(knife.transform(grip, new Vector3f()));
		to[3] = moved.x;
		to[4] = moved.y;
		to[5] = moved.z;
		store(knife, to, 0);
		store(knife.conjugate(new Quaternionf()).mul(forearm), to, arm);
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
