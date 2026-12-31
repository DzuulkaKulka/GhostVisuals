package com.ghostvisuals.client.module.modules.visuals;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.ghostvisuals.client.gui.Photos;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
//#if 26.2 1.21.11
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
//#endif

import java.util.Arrays;
import java.util.Locale;

public final class Sky extends Module {
    // Configs store the style index. Append new entries to preserve saved selections.
    // Zenith and horizon are measured from the photo of the same name, so the fog meets it without an edge.
    private record Style(String name, int zenith, int horizon, int clouds, float stars) {}
    private static final Style[] STYLES = {
        new Style("Fire",      0x4A3C57, 0xB86641, 0xE0A080, 0.00f),
        new Style("Boreal",    0x0F1A22, 0x3E525E, 0x578893, 0.80f),
        new Style("White",     0xBBC3CF, 0xDCD6CD, 0xFFFFFF, 0.00f),
        new Style("Amethyst",  0x1D1F3E, 0xA08CA4, 0xCCA5F6, 0.55f),
        new Style("Sakura",    0x71667F, 0xCE9B88, 0xFFE0EE, 0.00f),
        new Style("Glacier",   0x0D365F, 0xC3D6E1, 0xFFFFFF, 0.00f),
        new Style("Eclipse",   0x070A13, 0x3F2620, 0x3A2A30, 0.55f),
        new Style("Lagoon",    0x2F678E, 0xAAAB9F, 0xFFFFFF, 0.00f),
        new Style("Honey",     0x5F3B30, 0xCA9251, 0xFFE0A7, 0.00f),
        new Style("Midnight",  0x060D18, 0x1E3649, 0x3D487E, 1.00f),
        new Style("Opal",      0x505778, 0xD4C4C6, 0xF2EAFF, 0.00f),
        new Style("Graphite",  0x121417, 0x535658, 0x8C9098, 0.00f)
    };
    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("ghostvisuals", "pipeline/sky"))
            .withVertexShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/sky"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/sky"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_FAN).build();

    private static Sky instance;
    private final BooleanSetting customSky = add(new BooleanSetting("Custom sky", true));
    private final ModeSetting style = add(new ModeSetting("Style",
            Arrays.stream(STYLES).map(Style::name).toArray(String[]::new), 1));
    private final NumberSetting stars = add(new NumberSetting("Stars", 1f, 0f, 1f, 0.05f).asPercent());
    private final ColorSetting starColor = add(new ColorSetting("Star color"));
    private final BooleanSetting clouds = add(new BooleanSetting("Vanilla clouds", false));
    private static final float GAME_FOG = 10f, NEAREST_FOG = 12f;
    private final NumberSetting fog = add(new NumberSetting("Fog amount", GAME_FOG, 0f, 100f, 1f, "%"));
    private final BooleanSetting matchSky = add(new BooleanSetting("Fog matches sky", true));
    private final ColorSetting fogColor = add(new ColorSetting("Fog color"));
    private final NumberSetting darkness = add(new NumberSetting("Darkness", 0f, 0f, 1f, 0.05f).asPercent());
    private final BooleanSetting tint = add(new BooleanSetting("Tint", false));
    private final ColorSetting tintColor = add(new ColorSetting("Tint color"));
    private final NumberSetting tintStrength = add(new NumberSetting("Tint strength", 0.6f, 0f, 1f, 0.05f).asPercent());
    private final BooleanSetting water = add(new BooleanSetting("Custom water", false));
    private final ColorSetting waterColor = add(new ColorSetting("Water color").withoutRainbow());
    private final ModeSetting weather = add(new ModeSetting("Weather",
            new String[]{"Game", "Clear", "Rain", "Snow", "Thunder"}, 0));
    private final BooleanSetting prettyRain = add(new BooleanSetting("Pretty rain", true));
    private final BooleanSetting screenDrops = add(new BooleanSetting("Screen drops", true));
    private final ModeSetting time = add(new ModeSetting("Time",
            new String[]{"Game", "Sunrise", "Noon", "Sunset", "Night", "Midnight"}, 0));
    // Use the game's own day cycle so vanilla sky colours and light match the chosen time.
    private static final long[] TIMES = {0, 0, 6000, 12000, 15000, 18000};

    public static long visualTicks(long original) {
        if (!active() || instance.time.getIndex() == 0) return original;
        return original - Math.floorMod(original, 24000L) + TIMES[instance.time.getIndex()];
    }

    public static boolean isStyle(ModeSetting setting) {
        return instance != null && instance.style == setting;
    }

    public static int previewColor(int index, boolean horizon) {
        Style s = STYLES[index];
        return 0xFF000000 | (horizon ? s.horizon() : s.zenith());
    }

    public Sky() {
        super("Ambience", "Sky, fog, water, tint, darkness, weather and time of day", Category.VISUALS);
        instance = this;
        fogColor.showWhen(() -> !matchSky.get());
        waterColor.showWhen(water::get);
        style.showWhen(customSky::get);
        clouds.showWhen(customSky::get);
        stars.showWhen(() -> customSky.get() && starry());
        // without the custom sky it colours the game's own stars
        starColor.showWhen(() -> !customSky.get() || starry());
        tintColor.showWhen(tint::get);
        tintStrength.showWhen(tint::get);
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(RainFx::render);
    }

    /** Some of the skies have no stars at all. */
    private boolean starry() {
        return STYLES[style.getIndex()].stars() > 0f;
    }

    /** Colour filter over the whole world: RGB in 0..1 and strength, or null while off. Automatic is the client colour. */
    public static float[] tint() {
        if (instance == null || !instance.isEnabled() || !instance.tint.get()) return null;
        int rgb = instance.tintColor.rgb(com.ghostvisuals.client.gui.Theme.accent(), 0);
        return new float[]{(rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, instance.tintStrength.get()};
    }

    /** The colour picked for water, or -1 for the game's own. Automatic is the client colour. */
    static int waterColor() {
        return instance != null && instance.isEnabled() && instance.water.get()
                ? instance.waterColor.rgb(com.ghostvisuals.client.gui.Theme.accent(), 0) : -1;
    }

    public static boolean prettyRain() {
        return instance != null && instance.isEnabled() && instance.prettyRain.get();
    }

    public static boolean screenDrops() {
        return instance != null && instance.isEnabled() && instance.screenDrops.get();
    }

    public static boolean active() {
        if (instance == null || !instance.isEnabled()) return false;
        var level = Minecraft.getInstance().level;
        // Match SkyRenderer even when a server gives its arena a custom dimension key.
        // Translucent terrain (including glass) is composited over this sky by Minecraft.
//#if 26.2 1.21.11
        return level != null && level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD;
//#else
//$         return level != null && level.effects().skyType() == net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.OVERWORLD;
//#endif
    }

    /** The custom sky itself (colours, shader) is on. Fog, weather, time and darkness only need {@link #active()}. */
    public static boolean skyOn() {
        return active() && instance.customSky.get();
    }

    public static float worldDarkness() {
        return active() ? instance.darkness.get() : 0f;
    }

    private static String shown;

    /** The name of a style's photo: {@code photos/sky/<name>.jpg}, {@code photos/dot/<name>.jpg}. */
    public static String photoName(int index) {
        return STYLES[index].name().toLowerCase(Locale.ROOT);
    }

    /** The photo to draw on the sky disc, or null: no custom sky, or not read yet. A new style waits behind the old one. */
    public static Identifier photo() {
        if (!skyOn()) return null;
        String wanted = photoName(instance.style.getIndex());
        Identifier id = Photos.get("sky/" + wanted);
        if (id != null) {
            shown = wanted;
            return id;
        }
        return shown == null ? null : Photos.get("sky/" + shown);
    }

    // Only the sky disc uses this packed colour. Its opaque shader reads the style and its stars from alpha.
    // Black means: meet the fog at the horizon. With a fog colour of the user's own the photo keeps its horizon
    // while the fog is the game's, and takes that colour soon after it gets denser.
    public static int disc(int original) {
        if (!skyOn()) return original;
        if (photo() == null) return 0xFF000000 | STYLES[instance.style.getIndex()].zenith();
        int id = 0;
        for (int i = 0; i < STYLES.length; i++) if (photoName(i).equals(shown)) id = i;
        // coloured stars are the game's own ones, the small ones in the shader are white
        float small = instance.starColor.isAuto() ? STYLES[id].stars() * instance.stars.get() : 0f;
        return (Math.round(small * 15f) << 4 | id) << 24 | (instance.matchSky.get() ? 0 : horizon(STYLES[id].horizon()));
    }

    private static int horizon(int photo) {
        float mix = Math.min(1f, density() * 5f);
        int fog = instance.fogColor.rgb(com.ghostvisuals.client.gui.Theme.accent(), 0), out = 0;
        for (int s = 0; s <= 16; s += 8) out |= Math.round((photo >> s & 255) * (1f - mix) + (fog >> s & 255) * mix) << s;
        return Math.max(1, out); // 0 would mean the fog itself
    }

    /** Colour picked for the fog, or null for the game's own. Automatic is the client colour, as the menu shows it. */
    private static Integer pickedFog() {
        if (!instance.matchSky.get()) return instance.fogColor.rgb(com.ghostvisuals.client.gui.Theme.accent(), 0);
        return instance.customSky.get() ? STYLES[instance.style.getIndex()].horizon() : null;
    }

    /** The exact colour the fog must end up with, or null. The game would brighten it with Night Vision, even to white. */
    public static org.joml.Vector4f fogColor(org.joml.Vector4f original) {
        if (diving()) return WaterColor.fog(original);
        Integer rgb = active() && clear() ? pickedFog() : null;
        return rgb == null ? original : new org.joml.Vector4f((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, original.w);
    }

    /** The photos have a light of their own, so the game's square sun and moon stay away. */
    public static boolean hidesSun() {
        return skyOn();
    }

    public static float rainLevel(float original) {
        if (!active()) return original;
        return switch (instance.weather.getIndex()) {
            case 1 -> 0f;
            case 2, 3, 4 -> 1f;
            default -> original;
        };
    }

    public static float thunderLevel(float original) {
        if (!active()) return original;
        return switch (instance.weather.getIndex()) {
            case 1, 2, 3 -> 0f;
            case 4 -> 1f;
            default -> original;
        };
    }

    public static net.minecraft.world.level.biome.Biome.Precipitation precipitation(net.minecraft.world.level.biome.Biome.Precipitation original) {
        if (!active()) return original;
        return switch (instance.weather.getIndex()) {
            case 2, 4 -> net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
            case 3 -> net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
            case 1 -> net.minecraft.world.level.biome.Biome.Precipitation.NONE;
            default -> original;
        };
    }

//#if 26.2 1.21.11
    public static Object attributeOverride(EnvironmentAttribute<?> key, Object original) {
        if (!active()) return null;
        boolean custom = instance.customSky.get();
        Style s = STYLES[instance.style.getIndex()];
        if (key == EnvironmentAttributes.SKY_COLOR) {
            if (custom) return 0xFF000000 | s.zenith();
            return null;
        }
        if (key == EnvironmentAttributes.FOG_COLOR) {
            Integer fog = pickedFog();
            return fog == null ? null : (Object) (0xFF000000 | fog);
        }
        if (custom) {
            if (key == EnvironmentAttributes.CLOUD_COLOR) return instance.clouds.get() ? 0xFF000000 | s.clouds() : 0;
            if (key == EnvironmentAttributes.STAR_BRIGHTNESS) return s.stars() * .55f * instance.stars.get();
            if (key == EnvironmentAttributes.SUNRISE_SUNSET_COLOR) return 0;
        }
        return null;
    }
//#else
//$     public static int skyColor(int original) {
//$         return skyOn() ? 0xFF000000 | STYLES[instance.style.getIndex()].zenith() : original;
//$     }
//$
//$     public static int cloudColor(int original) {
//$         return skyOn() ? 0xFF000000 | STYLES[instance.style.getIndex()].clouds() : original;
//$     }
//$
//$     public static boolean noClouds() {
//$         return skyOn() && !instance.clouds.get();
//$     }
//$
//$     public static float starBrightness(float original) {
//$         return skyOn() ? STYLES[instance.style.getIndex()].stars() * .55f * instance.stars.get() : original;
//$     }
//#endif

    /** Tints the game's stars; {@code color} carries their brightness in every channel. */
    public static org.joml.Vector4f starColor(org.joml.Vector4f color) {
        if (!active() || instance.starColor.isAuto()) return color;
        int rgb = instance.starColor.rgb(0xFFFFFF, 0);
        return new org.joml.Vector4f(color.x * (rgb >> 16 & 255) / 255f, color.y * (rgb >> 8 & 255) / 255f,
                color.z * (rgb & 255) / 255f, color.w);
    }

    /** The old slider went from 0 to 3 with the game's fog at 1. Gives the new value that looks the same. */
    public static float fogAmount(float old) {
        if (old <= 1f) return GAME_FOG * Math.max(0f, old);
        return Math.min(100f, 28f + 25f * (float) (Math.log(old / 1.05) / Math.log(3 / 1.05)));
    }

    /** False when the fog is the game's own business. */
    private static boolean changesFog() {
        return active() && instance.fog.get() != GAME_FOG && clear();
    }

    /** The player's eyes are in plain air. Water, lava, snow and blindness keep the fog of the game. */
    private static boolean clear() {
        var p = Minecraft.getInstance().player;
        return p != null && !p.isUnderWater() && !p.isInLava() && !p.isInPowderSnow && !blind(p);
    }

    /** The eyes are under water and see through it. */
    private static boolean diving() {
        var p = Minecraft.getInstance().player;
        return p != null && Minecraft.getInstance().gameRenderer.mainCamera().getFluidInCamera() == net.minecraft.world.level.material.FogType.WATER && !blind(p);
    }

    private static boolean blind(net.minecraft.world.entity.LivingEntity p) {
        return p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
                || p.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
    }

    /** 0 at the game's own fog, 1 at the densest; below the game's fog it stays 0. */
    private static float density() {
        return Math.max(0f, (instance.fog.get() - GAME_FOG) / (100f - GAME_FOG));
    }

    /** Below the game's fog: how many times further away it moves. Out of sight at 0%. */
    private static float further() {
        return (float) Math.pow(40, Math.max(0f, 1f - instance.fog.get() / GAME_FOG));
    }

    /** Every step of the slider takes the same share of the view, which looks even; dividing the distance does not. */
    private static float fogEnd(float end) {
        return end * further() * (float) Math.pow(Math.min(NEAREST_FOG, end) / end, density());
    }

    /** The start slides from the game's place to the eye, so there is no jump when the slider leaves the game's fog. */
    private static float fogStart(float start, float end) {
        return start * (fogEnd(end) / end) * (1f - density());
    }

    /** The sky keeps a part of itself in dense fog, or its photo would be lost. It is close, so it clears with small steps. */
    private static float skyFog(float end) {
        return end * (float) Math.pow(8, Math.max(0f, 1f - instance.fog.get() / GAME_FOG)) * (float) Math.pow(3, -density());
    }

    /** Applies the Fog amount slider to the distances Minecraft is about to render with. */
//#if 26.2 1.21.11
    public static void scaleFog(net.minecraft.client.renderer.fog.FogData d) {
        if (!changesFog()) return;
        d.environmentalStart = fogStart(d.environmentalStart, d.environmentalEnd);
        d.environmentalEnd = fogEnd(d.environmentalEnd);
        d.renderDistanceStart = fogStart(d.renderDistanceStart, d.renderDistanceEnd);
        d.renderDistanceEnd = fogEnd(d.renderDistanceEnd);
        d.skyEnd = skyFog(d.skyEnd);
        d.cloudEnd = skyFog(d.cloudEnd);
    }
//#else
//$     public static net.minecraft.client.renderer.FogParameters scaleFog(net.minecraft.client.renderer.FogParameters d, boolean sky) {
//$         if (!changesFog()) return d;
//$         return new net.minecraft.client.renderer.FogParameters(sky ? skyFog(d.start()) : fogStart(d.start(), d.end()),
//$                 sky ? skyFog(d.end()) : fogEnd(d.end()), d.shape(), d.red(), d.green(), d.blue(), d.alpha());
//$     }
//#endif
}
