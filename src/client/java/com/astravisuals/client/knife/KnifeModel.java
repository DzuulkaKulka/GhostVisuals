package com.astravisuals.client.knife;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;

/** Bones, faces and sampled animations exported from butterfly.bbmodel by src/export_mod.py. */
final class KnifeModel {
	/** Per vertex: x y z u v nx ny nz, four vertices per face, model pixels. */
	record Bone(String name, int parent, float px, float py, float pz, float[] vertices) {
		float[] pivot() {
			return new float[] {px, py, pz};
		}
	}

	record Animation(String name, float length, int rate, float[][] frames) {
		void sample(float time, float[] out) {
			float f = Math.clamp(time * rate, 0.0F, frames.length - 1);
			int i = Math.min((int) f, frames.length - 2);
			float a = f - i;
			for (int c = 0; c < out.length; c++) {
				out[c] = frames[i][c] + (frames[i + 1][c] - frames[i][c]) * a;
			}
		}
	}

	static Bone[] bones;
	static final Map<String, Animation> ANIMATIONS = new HashMap<>();
	/** Model pixels to the first person view of the right hand. */
	static final Matrix4f FIRST_PERSON = new Matrix4f();
	/** Rotation xyz and position xyz for every bone. */
	static int channels;

	private KnifeModel() {
	}

	static int index(String bone) {
		for (int i = 0; i < bones.length; i++) {
			if (bones[i].name.equals(bone)) {
				return i;
			}
		}
		return -1;
	}

	static void load() {
		try (InputStream raw = KnifeModel.class.getResourceAsStream("/assets/butterfly/butterfly.anim")) {
			if (raw == null) {
				throw new IOException("butterfly.anim is missing from the mod jar");
			}
			DataInputStream in = new DataInputStream(new BufferedInputStream(raw));
			float[] m = floats(in, 16);
			FIRST_PERSON.set(m);
			bones = new Bone[in.readInt()];
			channels = bones.length * 6;
			for (int i = 0; i < bones.length; i++) {
				bones[i] = new Bone(in.readUTF(), in.readInt(), in.readFloat(), in.readFloat(), in.readFloat(), floats(in, in.readInt() * 32));
			}
			int count = in.readInt();
			for (int i = 0; i < count; i++) {
				String name = in.readUTF();
				float length = in.readFloat();
				int rate = in.readInt();
				float[][] frames = new float[in.readInt()][];
				for (int f = 0; f < frames.length; f++) {
					frames[f] = floats(in, channels);
				}
				ANIMATIONS.put(name, new Animation(name, length, rate, frames));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Same order as Blockbench: move to the pivot, rotate Z Y X, move back, parents first. */
	static Matrix4f[] pose(float[] c) {
		Matrix4f[] out = new Matrix4f[bones.length];
		for (int i = 0; i < bones.length; i++) {
			Bone b = bones[i];
			int k = i * 6;
			Matrix4f m = b.parent < 0 ? new Matrix4f() : new Matrix4f(out[b.parent]);
			float d = (float) (Math.PI / 180.0);
			m.translate(b.px + c[k + 3], b.py + c[k + 4], b.pz + c[k + 5]).rotateZYX(c[k + 2] * d, c[k + 1] * d, c[k] * d).translate(-b.px, -b.py, -b.pz);
			out[i] = m;
		}
		return out;
	}

	private static float[] floats(DataInputStream in, int n) throws IOException {
		float[] r = new float[n];
		for (int i = 0; i < n; i++) {
			r[i] = in.readFloat();
		}
		return r;
	}
}
