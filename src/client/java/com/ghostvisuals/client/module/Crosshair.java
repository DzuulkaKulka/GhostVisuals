package com.ghostvisuals.client.module;

import com.ghostvisuals.client.crosshair.CrosshairArt;
import com.ghostvisuals.client.gui.CrosshairEditorScreen;
import com.ghostvisuals.client.module.setting.ActionSetting;
import com.ghostvisuals.client.module.setting.ArtSetting;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/** Your own drawing instead of the crosshair of the game. */
public final class Crosshair extends Module {
    private static Crosshair instance;

    public final ArtSetting art = new ArtSetting("Drawing", CrosshairArt.preset(4, 0xFFFFFFFF));
    public final NumberSetting size;
    public final NumberSetting opacity;
    public final BooleanSetting outline;
    public final BooleanSetting onTarget;
    private final ColorSetting targetColor;

    private int[] runs;
    private int runsOf = -1;
    private boolean runsOutline;

    public Crosshair() {
        super("Crosshair", "Draw your own pixel by pixel or pick one", Category.VISUALS);
        instance = this;
        add(new ActionSetting("Crosshair editor", "Open", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new CrosshairEditorScreen(mc.gui.screen(), this));
        }));
        add(art);
        size = add(new NumberSetting("Pixel size", 3f, 1f, 8f, 1f, " px"));
        opacity = add(new NumberSetting("Opacity", 1f, .1f, 1f, .05f).asPercent());
        outline = add(new BooleanSetting("Dark outline", false));
        onTarget = add(new BooleanSetting("Color on target", false));
        targetColor = add(new ColorSetting("Target color", 0xFF4455).withAuto(0xFF4455).showWhen(onTarget::get));
    }

    /** The rectangles of the drawing as it is now. */
    public int[] runs() {
        if (runs == null || runsOf != art.changes() || runsOutline != outline.get()) {
            runsOf = art.changes();
            runsOutline = outline.get();
            runs = CrosshairArt.runs(art.get(), runsOutline);
        }
        return runs;
    }

    /** Draws it in the middle of the screen; false leaves the game's own crosshair. */
    public static boolean draw(GuiGraphicsExtractor ctx) {
        Crosshair c = instance;
        if (c == null || !c.isEnabled()) return false;
        var window = Minecraft.getInstance().getWindow();
        int cell = Math.round(c.size.get()), side = CrosshairArt.N * cell;
        float scale = (float) window.getGuiScale();
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.scale(1f / scale, 1f / scale);
        c.paint(ctx, (window.getWidth() - side) / 2, (window.getHeight() - side) / 2, cell, aimed() && c.onTarget.get(), Integer.MAX_VALUE);
        pose.popMatrix();
        return true;
    }

    /** Whole pixels only, so nothing is blurred. Cells further than {@code reach} from the middle are cut off. */
    public void paint(GuiGraphicsExtractor ctx, int left, int top, int cell, boolean target, int reach) {
        int tint = target ? targetColor.rgb(0xFF4455, 0f) : -1, half = CrosshairArt.N * cell / 2;
        int x0 = left, x1 = left, y0 = top, y1 = top;
        if (reach != Integer.MAX_VALUE) {
            x0 += half - reach;
            x1 += half + reach;
            y0 += half - reach;
            y1 += half + reach;
        }
        int[] r = runs();
        for (int i = 0; i < r.length; i += 4) {
            int x = left + r[i] * cell, y = top + r[i + 1] * cell, right = x + r[i + 2] * cell, bottom = y + cell, color = r[i + 3];
            if (reach != Integer.MAX_VALUE) {
                x = Math.max(x, x0);
                right = Math.min(right, x1);
                y = Math.max(y, y0);
                bottom = Math.min(bottom, y1);
                if (x >= right || y >= bottom) continue;
            }
            if (tint >= 0 && (color & 0xFFFFFF) != 0) color = color & 0xFF000000 | tint;
            ctx.fill(x, y, right, bottom, Math.round((color >>> 24) * opacity.get()) << 24 | color & 0xFFFFFF);
        }
    }

    /** Someone alive and visible is within reach. */
    private static boolean aimed() {
        Minecraft mc = Minecraft.getInstance();
        return mc.crosshairPickEntity instanceof LivingEntity e && e.isAlive() && mc.player != null && !e.isInvisibleTo(mc.player);
    }
}
