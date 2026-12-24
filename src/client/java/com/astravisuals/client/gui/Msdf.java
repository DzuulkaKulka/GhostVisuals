package com.astravisuals.client.gui;

import com.astravisuals.client.mixin.SkyTextType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.astravisuals.AstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** GPU multi-channel SDF text and icon renderer using BKClient's MSDF atlases. */
public final class Msdf {

    private Msdf() {}

    public enum Face {
        MEDIUM("medium"), REGULAR("regular"), ICONS("lucide_icons");

        final String file;

        Face(String file) {
            this.file = file;
        }
    }

    // Lucide glyphs (same code points as BKClient's LucideIcons)
    public static final int SWORDS = 0xE100;
    public static final int MOVE = 0xE101;
    public static final int EYE = 0xE102;
    public static final int MORE = 0xE104;
    public static final int PALETTE = 0xE107;
    public static final int GAUGE = 0xE10F;
    public static final int STAR = 0xE108;
    public static final int STAR_FILLED = 0xE109;
    public static final int PANEL = 0xE12D;
    public static final int KEYBOARD = 0xE118;
    public static final int SAVE = 0xE114;
    public static final int TRASH = 0xE129;
    public static final int FOLDER = 0xE136;
    public static final int RESET = 0xE12A;
    public static final int CLOCK = 0xE117;
    public static final int COPY = 0xE106;
    public static final int SPARKLES = 0xE10E;
    public static final int MUSIC = 0xE120;
    public static final int PREVIOUS = 0xE121;
    public static final int NEXT = 0xE122;
    public static final int PLAY = 0xE123;
    public static final int PAUSE = 0xE124;
    public static final int CHECK = 0xE10A;
    public static final int CROSS = 0xE10B;
    public static final int GLOBE = 0xE11C;
    public static final int INFO = 0xE10C;
    public static final int SHIELD = 0xE119;
    public static final int LOCK = 0xE12C;

    /** Cap height as a fraction of the em; used to centre text on a line. */
    public static final float CAP_HEIGHT = 0.72f;

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/msdf"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    private static final RenderPipeline SKY_TEXT = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/sky_text"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sky_text"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new com.mojang.blaze3d.pipeline.DepthStencilState(
                    com.mojang.blaze3d.platform.CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    private static final RenderPipeline FLOAT_TEXT = RenderPipeline.builder()
            .withShaderDefine("LYRIC_CONTRAST", 1)
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/float_text"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new com.mojang.blaze3d.pipeline.DepthStencilState(
                    com.mojang.blaze3d.platform.CompareOp.ALWAYS_PASS, false))
            .build();

    private static final RenderPipeline WORLD_TEXT = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/world_text"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/msdf"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new com.mojang.blaze3d.pipeline.DepthStencilState(
                    com.mojang.blaze3d.platform.CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();

    private record Glyph(float advance, boolean visible,
                         float pl, float pb, float pr, float pt,
                         float al, float ab, float ar, float at) {}

    private static final class FontData {
        int atlasW;
        int atlasH;
        float range;
        final Map<Integer, Glyph> glyphs = new HashMap<>();
        final Map<Long, Float> kerning = new HashMap<>();
        Identifier texture;
    }

    private static final Map<Face, FontData> FONTS = new EnumMap<>(Face.class);
    private static final java.util.Set<Face> FAILED = java.util.EnumSet.noneOf(Face.class);

    private static FontData font(Face face) {
        FontData data = FONTS.get(face);
        if (data != null || FAILED.contains(face)) return data;
        try {
            Identifier json = Identifier.fromNamespaceAndPath("astravisuals", "msdf/" + face.file + ".json");
            try (Reader reader = new InputStreamReader(
                    Minecraft.getInstance().getResourceManager().getResourceOrThrow(json).open(),
                    StandardCharsets.UTF_8)) {
                data = parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
            data.texture = Identifier.fromNamespaceAndPath("astravisuals", "textures/msdf/" + face.file + ".png");
            FONTS.put(face, data);
            return data;
        } catch (Exception e) {
            AstraMod.LOGGER.error("Failed to load MSDF font {}", face.file, e);
            FAILED.add(face);
            return null;
        }
    }

    private static FontData parse(JsonObject root) {
        FontData d = new FontData();
        JsonObject atlas = root.getAsJsonObject("atlas");
        d.atlasW = atlas.get("width").getAsInt();
        d.atlasH = atlas.get("height").getAsInt();
        d.range = atlas.get("distanceRange").getAsFloat();

        for (JsonElement e : root.getAsJsonArray("glyphs")) {
            JsonObject g = e.getAsJsonObject();
            int code = g.get("unicode").getAsInt();
            float advance = g.get("advance").getAsFloat();
            if (g.has("planeBounds") && g.has("atlasBounds")) {
                JsonObject p = g.getAsJsonObject("planeBounds");
                JsonObject a = g.getAsJsonObject("atlasBounds");
                d.glyphs.put(code, new Glyph(advance, true,
                        p.get("left").getAsFloat(), p.get("bottom").getAsFloat(),
                        p.get("right").getAsFloat(), p.get("top").getAsFloat(),
                        a.get("left").getAsFloat(), a.get("bottom").getAsFloat(),
                        a.get("right").getAsFloat(), a.get("top").getAsFloat()));
            } else {
                d.glyphs.put(code, new Glyph(advance, false, 0, 0, 0, 0, 0, 0, 0, 0));
            }
        }

        if (root.has("kerning")) {
            JsonArray kern = root.getAsJsonArray("kerning");
            for (JsonElement e : kern) {
                JsonObject k = e.getAsJsonObject();
                long key = ((long) k.get("unicode1").getAsInt() << 32) | k.get("unicode2").getAsInt();
                d.kerning.put(key, k.get("advance").getAsFloat());
            }
        }
        return d;
    }

    // ── Measuring ─────────────────────────────────────────────────────

    public static float width(Face face, String text, float size) {
        FontData d = font(face);
        text = com.astravisuals.client.module.modules.player.NameChanger.apply(text);
        if (d == null || text == null || text.isEmpty()) return 0f;
        float w = 0f;
        int prev = -1;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            Glyph g = d.glyphs.get(cp);
            if (g == null) {
                GlyphFallback.Glyph other = GlyphFallback.get(cp);
                if (other != null) {
                    w += other.advance();
                    prev = -1;
                    continue;
                }
                g = d.glyphs.get((int) '?');
                if (g == null) continue;
            }
            if (prev >= 0) w += d.kerning.getOrDefault(((long) prev << 32) | cp, 0f);
            w += g.advance();
            prev = cp;
        }
        return w * size;
    }

    // ── Drawing ───────────────────────────────────────────────────────

    /** Draws text with its baseline at {@code baseline}. */
    public static void text(GuiGraphicsExtractor ctx, Face face, String text,
                            float x, float baseline, float size, int color) {
        layout(face, text, x, baseline, size, color,
                (id,w,h,r,q,c) -> submit(ctx,id,w,h,r,q,c));
    }

    private interface Sink {
        void draw(Identifier id, int w, int h, float range, List<float[]> quads, int color);
    }

    private static void layout(Face face, String text, float x, float baseline, float size, int color, Sink sink) {
        FontData d = font(face);
        text = com.astravisuals.client.module.modules.player.NameChanger.apply(text);
        if (d == null || text == null || text.isEmpty() || (color >>> 24) == 0 || size <= 0f) return;

        List<float[]> quads = new ArrayList<>(text.length());
        Map<Integer, List<float[]>> extra = null;
        float pen = x;
        int prev = -1;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            Glyph g = d.glyphs.get(cp);
            if (g == null) {
                GlyphFallback.Glyph other = GlyphFallback.get(cp);
                if (other != null) {
                    if (other.page() >= 0) {
                        if (extra == null) extra = new HashMap<>();
                        extra.computeIfAbsent(other.page(), k -> new ArrayList<>())
                                .add(fallbackQuad(other, pen, baseline, size));
                    }
                    pen += other.advance() * size;
                    prev = -1;
                    continue;
                }
                g = d.glyphs.get((int) '?');
                if (g == null) continue;
            }
            if (prev >= 0) pen += d.kerning.getOrDefault(((long) prev << 32) | cp, 0f) * size;
            if (g.visible()) {
                quads.add(quad(d, g, pen, baseline, size));
            }
            pen += g.advance() * size;
            prev = cp;
        }
        sink.draw( d.texture, d.atlasW, d.atlasH, d.range, quads, color);
        if (extra != null) {
            for (Map.Entry<Integer, List<float[]>> page : extra.entrySet()) {
                sink.draw( GlyphFallback.texture(page.getKey()), GlyphFallback.PAGE, GlyphFallback.PAGE,
                        GlyphFallback.RANGE, page.getValue(), color);
            }
        }
    }

    private static final Map<Identifier, RenderType> SKY_TYPES = new HashMap<>();

    public static void skyText(LevelRenderContext ctx, String text, float elevation, float em, int color, boolean shadow) {
        float width = width(Face.MEDIUM, text, 1f);
        if (width <= 0) return;
        float unit = Math.min(em, 1.24f / width);
        layout(Face.MEDIUM, text, -width * .5f, CAP_HEIGHT * .5f, 1f, color, (id,w,h,r,quads,c) -> {
            if (quads.isEmpty()) return;
            RenderType type = SKY_TYPES.computeIfAbsent(id, key -> SkyTextType.ghost$create("ghost_sky_text",
                    RenderSetup.builder(SKY_TEXT).withTexture("Sampler0", key,
                            () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)).createRenderSetup()));
            ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), type, (pose,vc) -> {
                for (int pass = shadow ? 0 : 1; pass <= 1; pass++) {
                    int tint = pass == 0 ? ((c >>> 24) / 2 << 24) : c;
                    float bias = pass == 0 ? .055f : 0f;
                    for (int side = 0; side < 4; side++) {
                        for (float[] q : quads) for (int i = 0; i < 4; i++) {
                            int x = i < 2 ? 0 : 2, y = i == 1 || i == 2 ? 3 : 1;
                            double az = side * Math.PI / 2 + (q[x] + bias) * unit;
                            double el = elevation - (q[y] + bias) * unit;
                            float radius = 96f * (float)Math.cos(el);
                            vc.addVertex(pose, radius * (float)Math.sin(az), 96f * (float)Math.sin(el),
                                    -radius * (float)Math.cos(az)).setColor(tint).setUv(q[x+4],q[y+4])
                                    .setUv1(w,h).setUv2(Math.round(r*16),0).setNormal(0f,0f,0f);
                        }
                    }
                }
            });
        });
    }

    private static final Map<Identifier, RenderType> FLOAT_TYPES = new HashMap<>();

    /**
     * Flat text card in the world (camera-relative coordinates), drawn over blocks. The card is centred at
     * (cx, cy, cz); r and u are the world-space vectors of one text unit along the baseline and upwards.
     */
    public static void billboardText(LevelRenderContext ctx, String text, float cx, float cy, float cz,
                                     float rx, float ry, float rz, float ux, float uy, float uz,
                                     int color, boolean shadow) {
        billboardText(ctx, text, cx, cy, cz, rx, ry, rz, ux, uy, uz, color, shadow, false);
    }

    private static final Map<Identifier, RenderType> WORLD_TYPES = new HashMap<>();

    /** Same card, optionally hidden behind blocks (depth tested) so it can be used for world particles. */
    public static void billboardText(LevelRenderContext ctx, String text, float cx, float cy, float cz,
                                     float rx, float ry, float rz, float ux, float uy, float uz,
                                     int color, boolean shadow, boolean depthTest) {
        billboardText(ctx, Face.MEDIUM, text, cx, cy, cz, rx, ry, rz, ux, uy, uz, color, shadow, depthTest);
    }

    /** Same as above with a chosen font face (for example the icon font). */
    public static void billboardText(LevelRenderContext ctx, Face face, String text, float cx, float cy, float cz,
                                     float rx, float ry, float rz, float ux, float uy, float uz,
                                     int color, boolean shadow, boolean depthTest) {
        billboardText(ctx, face, text, cx, cy, cz, rx, ry, rz, ux, uy, uz, color, shadow, depthTest, 0f);
    }

    /** A depth tested card drawn four more times, {@code spread} to each corner, in one go: a thicker shape. */
    public static void chubbyBillboard(LevelRenderContext ctx, Face face, String text, float cx, float cy, float cz,
                                       float rx, float ry, float rz, float ux, float uy, float uz, int color, float spread) {
        billboardText(ctx, face, text, cx, cy, cz, rx, ry, rz, ux, uy, uz, color, false, true, spread);
    }

    private static void billboardText(LevelRenderContext ctx, Face face, String text, float cx, float cy, float cz,
                                      float rx, float ry, float rz, float ux, float uy, float uz,
                                      int color, boolean shadow, boolean depthTest, float spread) {
        float width = width(face, text, 1f);
        if (width <= 0) return;
        layout(face, text, -width * .5f, CAP_HEIGHT * .5f, 1f, color, (id,w,h,r,quads,c) -> {
            if (quads.isEmpty()) return;
            RenderType type = (depthTest ? WORLD_TYPES : FLOAT_TYPES).computeIfAbsent(id, key -> SkyTextType.ghost$create(depthTest ? "ghost_world_text" : "ghost_float_text",
                    RenderSetup.builder(depthTest ? WORLD_TEXT : FLOAT_TEXT).withTexture("Sampler0", key,
                            () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)).createRenderSetup()));
            ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), type, (pose,vc) -> {
                // Feather the shadow vertically, keeping the baseline crisp on stained glass.
                int layers = depthTest ? 1 : 3;
                for (int pass = shadow ? layers : 0; pass >= 0; pass--) {
                    int tint = c;
                    float bias = 0f;
                    if (pass > 0) {
                        if (depthTest) {
                            tint = ((c >>> 24) / 2 << 24);
                            bias = .032f;
                        } else {
                            int shade = ((c & 0xfcfcfc) >>> 2) + 0x08091c;
                            tint = (Math.round((c >>> 24) * (.26f - .06f * pass)) << 24) | shade;
                            bias = .018f * pass;
                        }
                    }
                    for (int copy = spread > 0f ? 0 : 4; copy < 5; copy++)
                    for (float[] q : quads) for (int i = 0; i < 4; i++) {
                        int x = i < 2 ? 0 : 2, y = i == 1 || i == 2 ? 3 : 1;
                        float sx = copy == 4 ? 0f : (copy & 1) == 0 ? -spread : spread;
                        float sy = copy == 4 ? 0f : (copy & 2) == 0 ? -spread : spread;
                        float qx = q[x] + (depthTest ? bias : 0f) + sx, qy = q[y] + bias - sy;
                        vc.addVertex(pose, cx + rx * qx - ux * qy, cy + ry * qx - uy * qy, cz + rz * qx - uz * qy)
                                .setColor(tint).setUv(q[x+4],q[y+4])
                                .setUv1(w,h).setUv2(Math.round(r*16),0).setNormal(!depthTest && pass == 0 ? .10f : 0f,0f,0f);
                    }
                }
            });
        });
    }

    /** Width of a line in text units (multiply by the unit size to get world size). */
    public static float textWidth(String text) {
        return width(Face.MEDIUM, text, 1f);
    }

    private static float[] fallbackQuad(GlyphFallback.Glyph g, float pen, float baseline, float size) {
        float page = GlyphFallback.PAGE;
        return new float[]{pen + g.pl() * size, baseline - g.pt() * size, pen + g.pr() * size,
                baseline - g.pb() * size, g.u() / page, g.v() / page, (g.u() + g.w()) / page,
                (g.v() + g.h()) / page};
    }

    /** Draws an icon glyph inside a {@code size} x {@code size} box with its top-left at (x, y). */
    public static void icon(GuiGraphicsExtractor ctx, int codepoint, float x, float y, float size, int color) {
        FontData d = font(Face.ICONS);
        if (d == null || (color >>> 24) == 0 || size <= 0f) return;
        Glyph g = d.glyphs.get(codepoint);
        if (g == null || !g.visible()) return;
        List<float[]> quads = new ArrayList<>(1);
        quads.add(quad(d, g, x, y + size, size));
        submit(ctx, d.texture, d.atlasW, d.atlasH, d.range, quads, color);
    }

    private static float[] quad(FontData d, Glyph g, float pen, float baseline, float size) {
        // Inset by half a texel on every side so bilinear sampling never reads a neighbouring glyph.
        float spanX = g.pr() - g.pl();
        float spanY = g.pt() - g.pb();
        float atlasW = g.ar() - g.al();
        float atlasH = g.at() - g.ab();
        float ix = atlasW > 1f && spanX > 0f ? 0.5f / (atlasW / spanX) : 0f;
        float iy = atlasH > 1f && spanY > 0f ? 0.5f / (atlasH / spanY) : 0f;

        float x0 = pen + (g.pl() + ix) * size;
        float x1 = pen + (g.pr() - ix) * size;
        float y0 = baseline - (g.pt() - iy) * size;
        float y1 = baseline - (g.pb() + iy) * size;
        float u0 = (g.al() + 0.5f) / d.atlasW;
        float u1 = (g.ar() - 0.5f) / d.atlasW;
        float v0 = (d.atlasH - g.at() + 0.5f) / d.atlasH;
        float v1 = (d.atlasH - g.ab() - 0.5f) / d.atlasH;
        return new float[]{x0, y0, x1, y1, u0, v0, u1, v1};
    }

    private static void submit(GuiGraphicsExtractor ctx, Identifier atlas, int atlasW, int atlasH, float range,
                               List<float[]> quads, int color) {
        if (quads.isEmpty()) return;

        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float[] q : quads) {
            minX = Math.min(minX, q[0]);
            minY = Math.min(minY, q[1]);
            maxX = Math.max(maxX, q[2]);
            maxY = Math.max(maxY, q[3]);
        }

        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, minX - 1f, minY - 1f, maxX - minX + 2f, maxY - minY + 2f);
        if (bounds == null) return;

        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(atlas);
        TextureSetup setup = TextureSetup.singleTexture(texture.getTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));

        ctx.guiRenderState.addGuiElement(new State(pose, quads.toArray(new float[0][]), color,
                atlasW, atlasH, Math.round(range * 16f), setup, ctx.scissorStack.peek(), bounds));
    }

    private record State(Matrix3x2fc pose, float[][] quads, int color, int atlasW, int atlasH, int range16,
                         TextureSetup textureSetup, ScreenRectangle scissorArea, ScreenRectangle bounds)
            implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            for (float[] q : quads) {
                vertex(vc, q[0], q[1], q[4], q[5]);
                vertex(vc, q[0], q[3], q[4], q[7]);
                vertex(vc, q[2], q[3], q[6], q[7]);
                vertex(vc, q[2], q[1], q[6], q[5]);
            }
        }

        private void vertex(VertexConsumer vc, float x, float y, float u, float v) {
            vc.addVertexWith2DPose(pose, x, y)
                    .setColor(color)
                    .setUv(u, v)
                    .setUv1(atlasW, atlasH)
                    .setUv2(range16, 0)
                    .setNormal(0f, 0f, 0f);
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }
    }
}
