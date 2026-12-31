package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The big title of a server and the line under it: one element, each of the two with its own size and place. */
public final class TitleHud extends HudElement {
    /** Read from the game's own overlay, which keeps counting while this element draws. */
    public interface Source {
        Component ghostvisuals$title();

        Component ghostvisuals$subtitle();

        /** 0 to 1, with the fades that the server asked for. */
        float ghostvisuals$titleAlpha(float partial);
    }

    private final BooleanSetting showTitle = option(new BooleanSetting("Show title", true));
    private final NumberSetting titleSize = option(new NumberSetting("Title size", 4f, .5f, 8f, .1f).asPercent(4f)).showWhen(showTitle::get);
    private final NumberSetting titleX = option(new NumberSetting("Title X", 0f, -200f, 200f, 1f).asSignedPercent()).showWhen(showTitle::get);
    private final NumberSetting titleY = option(new NumberSetting("Title Y", 0f, -100f, 100f, 1f).asSignedPercent()).showWhen(showTitle::get);
    private final BooleanSetting showSubtitle = option(new BooleanSetting("Show subtitle", true));
    private final NumberSetting subtitleSize = option(new NumberSetting("Subtitle size", 2f, .5f, 6f, .1f).asPercent(2f)).showWhen(showSubtitle::get);
    private final NumberSetting subtitleX = option(new NumberSetting("Subtitle X", 0f, -200f, 200f, 1f).asSignedPercent()).showWhen(showSubtitle::get);
    private final NumberSetting subtitleY = option(new NumberSetting("Subtitle Y", 0f, -100f, 100f, 1f).asSignedPercent()).showWhen(showSubtitle::get);

    private Component title, subtitle;
    private float shown, top;

    public TitleHud(BooleanSetting vis) {
        // the middle of the vanilla pair sits a little above the middle of the screen
        super("title", "Title", vis, H.CENTER, V.CENTER, 0, -6, null);
    }

    @Override public boolean replacesGame() {
        return true;
    }

    private static Source source(Minecraft mc) {
        //#if 26.2
        return (Source) mc.gui.hud;
        //#else
        //$ return (Source) mc.gui;
        //#endif
    }

    @Override
    public void measure(Minecraft mc, boolean editor) {
        Source from = source(mc);
        shown = from.ghostvisuals$title() == null ? 0f
                : from.ghostvisuals$titleAlpha(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        title = shown > 0f ? from.ghostvisuals$title() : null;
        subtitle = shown > 0f ? from.ghostvisuals$subtitle() : null;
        if (editor && title == null) {
            shown = 1f;
            title = Component.literal("Title");
            subtitle = Component.literal(com.ghostvisuals.client.Lang.polish() ? "Przykładowy subtitle" : "Sample subtitle");
        }
        if (!showTitle.get()) title = null;
        if (!showSubtitle.get()) subtitle = null;
        float oldW = w, oldH = h;
        w = h = 0f;
        if (title == null && subtitle == null || shown <= .03f) return;

        // Everything is measured from the middle of the screen, like in the game: the title 40 above it, the
        // subtitle 10 below. The box keeps room for both lines, so nothing jumps when only one is there.
        float half = 0f, bottom = -1000f;
        top = 1000f;
        if (title != null) half = Math.abs(titleX.get()) + mc.font.width(title) * titleSize.get() / 2f;
        if (subtitle != null) half = Math.max(half, Math.abs(subtitleX.get()) + mc.font.width(subtitle) * subtitleSize.get() / 2f);
        if (showTitle.get()) {
            top = titleTop();
            bottom = top + 9f * titleSize.get();
        }
        if (showSubtitle.get()) {
            top = Math.min(top, subtitleTop());
            bottom = Math.max(bottom, subtitleTop() + 9f * subtitleSize.get());
        }
        w = half * 2f;
        h = bottom - top;
        runtimeScale = Math.min(1f, (mc.getWindow().getGuiScaledWidth() - 8f) / (w * scale));
        // a new text takes its place at once instead of sliding there
        if (Math.abs(oldW - w) > .01f || Math.abs(oldH - h) > .01f) placed = false;
    }

    private float titleTop() {
        return -22f - 4.5f * titleSize.get() + titleY.get();
    }

    private float subtitleTop() {
        return 19f - 4.5f * subtitleSize.get() + subtitleY.get();
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        int color = HudStyle.a(0xFFFFFFFF, shown * alpha);
        if (title != null) line(ctx, title, x + w / 2f + titleX.get(), y + titleTop() - top, titleSize.get(), color);
        if (subtitle != null) line(ctx, subtitle, x + w / 2f + subtitleX.get(), y + subtitleTop() - top, subtitleSize.get(), color);
    }

    private static void line(GuiGraphicsExtractor ctx, Component text, float middle, float y, float size, int color) {
        var font = Minecraft.getInstance().font;
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(middle, y);
        pose.scale(size, size);
        pose.translate(-font.width(text) / 2f, 0f);
        ctx.text(font, text, 0, 0, color, true);
        pose.popMatrix();
    }
}
