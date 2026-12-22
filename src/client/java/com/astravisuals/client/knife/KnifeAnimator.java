package com.astravisuals.client.knife;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Decides which animation the held knife plays. Time runs on client ticks, so it stops when the game is paused. */
public final class KnifeAnimator {
	private static final float BLEND_SECONDS = 0.09F;
	private static long ticks;
	private static String current = "idle";
	private static double startedAt;
	private static double lastTime;
	private static boolean visible;
	private static boolean closed;
	private static float blend;
	private static float[] shown;
	private static float[] blendFrom;

	private KnifeAnimator() {
	}

	static void tick() {
		ticks++;
	}

	public static String current() {
		return current;
	}

	private static void play(String name, double now, float blendSeconds) {
		blendFrom = blendSeconds > 0 && shown != null ? shown.clone() : null;
		blend = blendSeconds;
		current = name;
		startedAt = now;
	}

	private static float elapsed() {
		return (float) (lastTime - startedAt);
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
		KnifeModel.Animation animation = KnifeModel.ANIMATIONS.get(current);
		float time = elapsed();
		if (time >= animation.length() && !current.equals("close")) {
			if (current.equals("idle")) {
				startedAt += animation.length() * Math.floor(time / animation.length());
			} else {
				double end = startedAt + animation.length();
				current = "idle";
				startedAt = end;
				blendFrom = null;
				animation = KnifeModel.ANIMATIONS.get(current);
			}
			time = elapsed();
		}
		float[] pose = new float[KnifeModel.channels];
		animation.sample(time, pose);
		if (blendFrom != null) {
			float a = Math.clamp(time / blend, 0.0F, 1.0F);
			a = a * a * (3 - 2 * a);
			int arm = KnifeModel.index("arm") * 6;
			for (int i = 0; i < pose.length; i += 6) {
				if (i == 0 || i == arm) {
					blendTurn(blendFrom, pose, i, a, i == arm);
					continue;
				}
				for (int k = i; k < i + 3; k++) {   // hinges must not pass their stops, so they blend by angle
					pose[k] = blendFrom[k] + (pose[k] - blendFrom[k]) * a;
				}
				for (int k = i + 3; k < i + 6; k++) {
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

	/** The whole knife and the arm take the shortest turn. An arm that changes sides swings around the handle instead of through it. */
	private static void blendTurn(float[] from, float[] to, int i, float a, boolean arm) {
		float d = (float) (Math.PI / 180.0);
		Quaternionf q0 = new Quaternionf().rotationZYX(from[i + 2] * d, from[i + 1] * d, from[i] * d);
		Quaternionf q1 = new Quaternionf().rotationZYX(to[i + 2] * d, to[i + 1] * d, to[i] * d);
		Vector3f away0 = q0.transform(new Vector3f(0, 0, 1));
		Vector3f away1 = q1.transform(new Vector3f(0, 0, 1));
		Quaternionf q = q0.slerp(q1, a);
		Vector3f e = q.getEulerAnglesZYX(new Vector3f());
		to[i] = e.x / d;
		to[i + 1] = e.y / d;
		to[i + 2] = e.z / d;
		Vector3f away = q.transform(new Vector3f(0, 0, 1)).mul(arm ? 3.0F * (1 - away0.dot(away1)) * 2 * a * (1 - a) : 0);
		for (int k = 0; k < 3; k++) {
			to[i + 3 + k] = from[i + 3 + k] + (to[i + 3 + k] - from[i + 3 + k]) * a + away.get(k);
		}
	}

	static float[] still() {
		float[] pose = new float[KnifeModel.channels];
		KnifeModel.ANIMATIONS.get("idle").sample(0, pose);
		return pose;
	}
}
