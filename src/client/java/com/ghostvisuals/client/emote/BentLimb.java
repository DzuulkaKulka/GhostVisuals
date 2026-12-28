package com.ghostvisuals.client.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.util.List;

/** Draws the boxes of a limb with a curve in the joint; the skin follows the curve. */
public final class BentLimb {

    private static final Vector3f POINT = new Vector3f(), NORMAL = new Vector3f();

    private BentLimb() {}

    public static void draw(List<ModelPart.Cube> cubes, float angle, float joint, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        float[] cuts = EmoteRig.cuts(joint);
        float[][] v = new float[4][];
        for (ModelPart.Cube cube : cubes) {
            for (var side : cube.polygons) {
                var corners = side.vertices();
                for (int i = 0; i < 4; i++) {
                    var c = corners[i];
                    //#if 26.2 1.21.11
                    v[i] = new float[]{c.x(), c.y(), c.z(), c.u(), c.v()};
                    //#else
                    //$ v[i] = new float[]{c.pos().x(), c.pos().y(), c.pos().z(), c.u(), c.v()};
                    //#endif
                }
                float nx = side.normal().x(), ny = side.normal().y(), nz = side.normal().z();
                // the two edges that run along the limb: 0-3 and 1-2, or 0-1 and 3-2
                int first = Math.abs(v[0][1] - v[1][1]) < 1e-3f ? 0 : 1;
                float[] a = v[first], b = v[first + 1], c = v[first + 2], d = v[(first + 3) % 4];
                float top = a[1], bottom = d[1];
                if (Math.abs(top - bottom) < 1e-3f) {
                    quad(a, b, c, d, 0, 1, nx, ny, nz, angle, joint, pose, out, light, overlay, color);
                    continue;
                }
                float from = 0;
                for (int i = 0; i <= cuts.length; i++) {
                    float to = i == cuts.length ? 1 : (cuts[top < bottom ? i : cuts.length - 1 - i] - top) / (bottom - top);
                    if (to <= from + 1e-4f || to > 1) continue;
                    quad(a, b, c, d, from, to, nx, ny, nz, angle, joint, pose, out, light, overlay, color);
                    from = to;
                }
            }
        }
    }

    private static void quad(float[] a, float[] b, float[] c, float[] d, float from, float to, float nx, float ny, float nz,
                             float angle, float joint, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        point(a, d, from, nx, ny, nz, angle, joint, pose, out, light, overlay, color);
        point(b, c, from, nx, ny, nz, angle, joint, pose, out, light, overlay, color);
        point(b, c, to, nx, ny, nz, angle, joint, pose, out, light, overlay, color);
        point(a, d, to, nx, ny, nz, angle, joint, pose, out, light, overlay, color);
    }

    private static void point(float[] p, float[] q, float t, float nx, float ny, float nz, float angle, float joint,
                              PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        Vector3f at = POINT.set(p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t, p[2] + (q[2] - p[2]) * t), n = NORMAL.set(nx, ny, nz);
        EmoteRig.bend(at, n, joint, angle);
        pose.pose().transformPosition(at.div(16f));
        pose.transformNormal(n.x, n.y, n.z, n);
        out.addVertex(at.x, at.y, at.z, color, p[3] + (q[3] - p[3]) * t, p[4] + (q[4] - p[4]) * t, overlay, light, n.x, n.y, n.z);
    }
}
