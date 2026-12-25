package com.astravisuals.client.module.modules.visuals;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.astravisuals.client.gui.Photos;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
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
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/sky"))
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sky"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sky"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_FAN).build();

    private static Sky instance;
    private final BooleanSetting customSky = add(new BooleanSetting("Custom sky", true));
    private final ModeSetting style = add(new ModeSetting("Style",
            Arrays.stream(STYLES).map(Style::name).toArray(String[]::new), 1));
    private final NumberSetting stars = add(new NumberSetting("Stars", 1f, 0f, 1f, 0.05f));
    private final ColorSetting starColor = add(new ColorSetting("Star color"));
    private final BooleanSetting clouds = add(new BooleanSetting("Vanilla clouds", false));
    private final NumberSetting fog = add(new NumberSetting("Fog", 1f, 0f, 3f, 0.05f));
    private final ColorSetting fogColor = add(new ColorSetting("Fog color"));
    private final NumberSetting darkness = add(new NumberSetting("Darkness", 0f, 0f, 1f, 0.05f));
    private final BooleanSetting tint = add(new BooleanSetting("Tint", false));
    private final ColorSetting tintColor = add(new ColorSetting("Tint color"));
    private final NumberSetting tintStrength = add(new NumberSetting("Tint strength", 0.6f, 0.05f, 1f, 0.05f));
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

    public static int markColor(boolean horizon) {
        return previewColor(instance == null ? 5 : instance.style.getIndex(), horizon);
    }

    public Sky() {
        super("Ambience", "Sky, fog, tint, darkness, weather and time of day", Category.VISUALS);
        instance = this;
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(RainFx::render);
    }

    /** Colour filter over the whole world: RGB in 0..1 and strength, or null while off. Automatic is the client colour. */
    public static float[] tint() {
        if (instance == null || !instance.isEnabled() || !instance.tint.get()) return null;
        int rgb = instance.tintColor.rgb(com.astravisuals.client.gui.Theme.accent(), 0);
        return new float[]{(rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, instance.tintStrength.get()};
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
    // Black means: meet the fog at the horizon. With a fog colour of the user's own the photo keeps its horizon instead.
    public static int disc(int original) {
        if (!skyOn()) return original;
        if (photo() == null) return 0xFF000000 | STYLES[instance.style.getIndex()].zenith();
        int id = 0;
        for (int i = 0; i < STYLES.length; i++) if (photoName(i).equals(shown)) id = i;
        // coloured stars are the game's own ones, the small ones in the shader are white
        float small = instance.starColor.isAuto() ? STYLES[id].stars() * instance.stars.get() : 0f;
        return (Math.round(small * 15f) << 4 | id) << 24 | (instance.fogColor.isAuto() ? 0 : STYLES[id].horizon());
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
            if (!instance.fogColor.isAuto()) return 0xFF000000 | instance.fogColor.rgb(0, 0);
            if (custom) return 0xFF000000 | s.horizon();
            return null;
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
//$     /** Colour of the fog, or null for the game's own. */
//$     public static Integer fogColor() {
//$         if (!active()) return null;
//$         if (!instance.fogColor.isAuto()) return instance.fogColor.rgb(0, 0);
//$         return instance.customSky.get() ? STYLES[instance.style.getIndex()].horizon() : null;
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

    /** Applies the Fog slider to the distances Minecraft is about to render with (above 1 = denser, below 1 = clearer). */
//#if 26.2 1.21.11
    public static void scaleFog(net.minecraft.client.renderer.fog.FogData d) {
        if (!active()) return;
        float f = instance.fog.get();
        if (f == 1f) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isUnderWater() || mc.player.isInLava()) return;
        float k = f <= 0.01f ? 40f : 1f / f;
        if (f > 1f) {
            // Dense fog must start from what is actually visible, not from the huge default distance.
            float end = Math.min(d.environmentalEnd, d.renderDistanceEnd);
            d.environmentalEnd = end * k;
            d.environmentalStart = Math.min(d.environmentalStart, d.renderDistanceStart) * k;
        } else {
            d.environmentalStart *= k;
            d.environmentalEnd *= k;
            d.renderDistanceStart *= k;
            d.renderDistanceEnd *= k;
        }
        d.skyEnd *= k;
        d.cloudEnd *= k;
    }
//#else
//$     public static net.minecraft.client.renderer.FogParameters scaleFog(net.minecraft.client.renderer.FogParameters d) {
//$         if (!active()) return d;
//$         float f = instance.fog.get();
//$         var mc = Minecraft.getInstance();
//$         if (f == 1f || mc.player == null || mc.player.isUnderWater() || mc.player.isInLava()) return d;
//$         float k = f <= 0.01f ? 40f : 1f / f;
//$         // dense fog begins at the eye, the way the newest game mixes it
//$         if (f > 1f) return new net.minecraft.client.renderer.FogParameters(0, d.end() * k,
//$                 com.mojang.blaze3d.shaders.FogShape.SPHERE, d.red(), d.green(), d.blue(), d.alpha());
//$         return new net.minecraft.client.renderer.FogParameters(d.start() * k, d.end() * k, d.shape(),
//$                 d.red(), d.green(), d.blue(), d.alpha());
//$     }
//#endif
}
