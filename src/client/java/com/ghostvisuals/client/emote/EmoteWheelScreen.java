package com.ghostvisuals.client.emote;

import com.ghostvisuals.client.GhostClient;
import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.gui.MenuDraw;
import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Ring;
import com.ghostvisuals.client.gui.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Hold the key, point at a dance and let go: it starts. A short tap leaves the wheel open for the mouse. */
public final class EmoteWheelScreen extends Screen {

    private static final int SLOTS = 8, PAGES = (Emotes.COUNT + SLOTS - 1) / SLOTS;
    private static final float TAU = (float) Math.PI * 2, OUTER = 128, INNER = 54, DEAD = 24;
    private static final int TAP = 220;

    private static int page;

    private final long opened = System.currentTimeMillis();
    private final float[] grown = new float[SLOTS];
    private long frame = System.nanoTime(), turned;
    private int hover = -1, big = -1, turnedBy;
    private float bigGrown;
    /** The key went down and has not come up yet; {@code real} once the keyboard itself said so. */
    private boolean held = true, real;

    public EmoteWheelScreen() {
        super(Component.literal(Lang.t("Emotes")));
        if (Emotes.playing()) page = Emotes.current() / SLOTS;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, Theme.withAlpha(0x000000, .32f * open()));
    }

    /** The wheel shrinks with the window and, with its hint, stays above the hotbar. */
    private float unit() {
        return Math.min(1.15f, Math.min((width - 16) / (2 * OUTER), (height - 51) / (2 * OUTER + 13)));
    }

    private float centreY() {
        return Math.min(height / 2f - 8 * unit(), height - 43 - (OUTER + 13) * unit());
    }

    private float open() {
        if (!Theme.guiAnimations()) return 1;
        float t = 1 - Math.min(1f, (System.currentTimeMillis() - opened) / 190f);
        return 1 - t * t * t;
    }

    private static int emote(int slot) {
        int emote = page * SLOTS + slot;
        return slot < 0 || emote >= Emotes.COUNT ? -1 : emote;
    }

    private int slot(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - centreY(), dead = DEAD * unit();
        if (dx * dx + dy * dy < dead * dead) return -1;
        int slot = Math.floorMod((int) Math.round(Math.atan2(dx, -dy) / TAU * SLOTS), SLOTS);
        return emote(slot) < 0 ? -1 : slot;
    }

    @Override
    public void tick() {
        super.tick();
        // you can keep walking while you choose
        var o = minecraft.options;
        for (KeyMapping key : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump}) key.setDown(GhostClient.held(key));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float passed = Math.min(.1f, (now - frame) / 1e9f), step = Theme.guiAnimations() ? 1 - (float) Math.exp(-passed * 18) : 1;
        frame = now;
        int over = slot(mouseX, mouseY);
        if (over != hover && over >= 0) bigGrown = 0;
        hover = over;
        watchKey();

        float open = open(), k = unit() * (.86f + .14f * open), cx = width / 2f, cy = centreY(), outer = OUTER * k;
        MenuDraw.glass(ctx, cx - outer, cy - outer, outer * 2, outer * 2, outer, open);
        int accent = Theme.highlight();
        float half = TAU / SLOTS / 2 - .018f;
        float slide = Theme.guiAnimations() ? Math.max(0, 1 - (System.currentTimeMillis() - turned) / 200f) : 0;
        float shift = turnedBy * slide * slide * TAU / SLOTS * .5f;
        for (int i = 0; i < SLOTS; i++) {
            grown[i] += ((i == hover ? 1 : 0) - grown[i]) * step;
            if (emote(i) < 0) continue;
            float a = TAU * i / SLOTS + shift, g = grown[i];
            Ring.slice(ctx, cx, cy, INNER * k, (OUTER - 5) * k, a, half, 7 * k, white(.045f * open), white(.075f * open));
            if (g > .01f) Ring.slice(ctx, cx, cy, INNER * k, (OUTER - 5) * k, a, half, 7 * k,
                    Theme.withAlpha(accent, .16f * g * open), Theme.withAlpha(accent, .62f * g * open));
            if (emote(i) == Emotes.current()) Ring.slice(ctx, cx, cy, (OUTER - 3.6f) * k, (OUTER - 1.6f) * k, a, half * .8f, 0,
                    Theme.withAlpha(accent, .9f * open), Theme.withAlpha(accent, .9f * open));
        }
        for (int i = 0; i < SLOTS && open > .3f; i++) {
            if (emote(i) < 0) continue;
            float a = TAU * i / SLOTS + shift, r = 91 * k, x = cx + (float) Math.sin(a) * r, y = cy - (float) Math.cos(a) * r;
            EmotePreview.draw(ctx, emote(i), x, y + 14 * k, (18 + 3.2f * grown[i]) * k, 0);
        }
        int chosen = hover >= 0 ? emote(hover) : Emotes.current();
        if (chosen != big) {
            big = chosen;
            bigGrown = 0;
        }
        bigGrown += (1 - bigGrown) * step;
        if (big >= 0 && open > .3f) EmotePreview.draw(ctx, big, cx, cy + 25 * k, (27 + 5 * bigGrown) * k * (hover >= 0 ? 1 : .92f), 0);
        ctx.nextStratum();

        for (int i = 0; i < SLOTS; i++) {
            if (emote(i) < 0) continue;
            float a = TAU * i / SLOTS + shift, r = 91 * k, x = cx + (float) Math.sin(a) * r, y = cy - (float) Math.cos(a) * r;
            label(ctx, Lang.t(Emotes.name(emote(i))), x, y + 22 * k, 46 * k, .74f * k, Theme.withAlpha(0xFFFFFF, (.72f + .28f * grown[i]) * open));
        }
        if (big >= 0) label(ctx, hover >= 0 ? Lang.t(Emotes.name(big)) : Lang.t("Stop"), cx, cy + 38 * k, 74 * k, .92f * k, Theme.withAlpha(0xFFFFFF, open));
        else {
            label(ctx, Lang.t("Emotes"), cx, cy - 3 * k, 80 * k, 1.05f * k, Theme.withAlpha(0xFFFFFF, open));
            label(ctx, Lang.t("Point at one"), cx, cy + 10 * k, 84 * k, .72f * k, Theme.withAlpha(0xFFFFFF, .62f * open));
        }
        float below = cy + outer + 13 * unit();
        for (int i = 0; i < PAGES; i++) {
            boolean here = i == page;
            float x = cx + (i - (PAGES - 1) / 2f) * 11;
            RenderUtils.rounded(ctx, x - (here ? 4 : 2), below - 2, here ? 8 : 4, 4, 2, here ? Theme.withAlpha(accent, open) : white(.4f * open));
        }
        String hint = held ? Lang.t("Let go to start, scroll for more") : Lang.t("Click to start, scroll for more");
        label(ctx, hint, cx, below + 13, width - 20, .78f, Theme.withAlpha(0xFFFFFF, .75f * open));
    }

    private static int white(float alpha) {
        return Theme.withAlpha(0xFFFFFF, alpha);
    }

    private static void label(GuiGraphicsExtractor ctx, String text, float x, float y, float room, float scale, int color) {
        float wide = RenderUtils.stringWidth(Msdf.Face.MEDIUM, text) * scale;
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, text, x, y, color, wide > room ? scale * room / wide : scale);
    }

    private void watchKey() {
        if (GhostClient.emoteKeyDown()) held = real = true;
        else if (real) {
            real = false;
            letGo();
        }
    }

    private void letGo() {
        if (!held) return;
        held = false;
        if (hover >= 0) pick(emote(hover));
        else if (Emotes.playing() || System.currentTimeMillis() - opened > TAP) pick(-1);
    }

    private void pick(int emote) {
        onClose();
        if (emote >= 0) Emotes.play(emote);
        else Emotes.stop();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() == 0) pick(emote(slot(event.x(), event.y())));
        else if (event.button() == 1) onClose();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sideways, double by) {
        if (by != 0) turn(by < 0 ? 1 : -1);
        return true;
    }

    private void turn(int by) {
        page = Math.floorMod(page + by, PAGES);
        turned = System.currentTimeMillis();
        turnedBy = by;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int number = event.key() - GLFW.GLFW_KEY_1;
        if (number >= 0 && number < SLOTS) {
            if (emote(number) >= 0) pick(emote(number));
            return true;
        }
        if (GhostClient.matchesEmoteKey(event)) {
            held = true;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (GhostClient.matchesEmoteKey(event)) {
            real = false;
            letGo();
            return true;
        }
        return super.keyReleased(event);
    }
}
