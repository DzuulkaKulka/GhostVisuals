package com.ghostvisuals.client.emote;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.GhostClient;
import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Round picker: point at a dance and click, or hold the key and let go over it. */
public final class EmoteWheelScreen extends Screen {

    private static final float RADIUS = 92f, TILE = 27f, DEAD = 34f;
    private final long opened = System.currentTimeMillis();
    private int hover = -1;

    public EmoteWheelScreen() {
        super(Component.literal(Lang.t("Emotes")));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x60000000);
    }

    private int slot(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (dx * dx + dy * dy < DEAD * DEAD) return -1;
        double turn = Math.atan2(dx, -dy) / (Math.PI * 2);
        return Math.floorMod((int) Math.round(turn * Emotes.NAMES.length), Emotes.NAMES.length);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        hover = slot(mouseX, mouseY);
        float cx = width / 2f, cy = height / 2f;
        float t = Math.min(1f, (System.currentTimeMillis() - opened) / 160f);
        float grow = 1f - (1f - t) * (1f - t);
        int accent = 0xFF000000 | Theme.highlight() & 0xFFFFFF;
        for (int i = 0; i < Emotes.NAMES.length; i++) {
            double a = Math.PI * 2 * i / Emotes.NAMES.length;
            float x = cx + (float) Math.sin(a) * RADIUS * grow, y = cy - (float) Math.cos(a) * RADIUS * grow;
            boolean over = i == hover;
            float r = (over ? TILE + 4f : TILE) * grow;
            RenderUtils.dot(ctx, x, y, r, over ? accent : 0xE6151518);
            int ink = over && Theme.isMono() ? 0xFF101012 : over ? Theme.onAccent() : 0xFFF2F2F5;
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Emotes.NAMES[i], x, y - 1f, ink, 0.82f);
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, String.valueOf(i + 1), x, y + 11f, ink & 0x90FFFFFF, 0.7f);
        }
        RenderUtils.dot(ctx, cx, cy, DEAD - 6f, 0xE6151518);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, hover >= 0 ? Emotes.NAMES[hover] : Emotes.playing() ? Lang.t("Stop") : Lang.t("Emotes"),
                cx, cy, 0xFFF2F2F5, 0.82f);
    }

    private void pick(int emote) {
        onClose();
        if (emote >= 0) Emotes.play(emote);
        else Emotes.stop();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() == 0) pick(slot(event.x(), event.y()));
        else onClose();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int number = event.key() - GLFW.GLFW_KEY_1;
        if (number >= 0 && number < Emotes.NAMES.length) {
            pick(number);
            return true;
        }
        if (GhostClient.matchesEmoteKey(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (GhostClient.matchesEmoteKey(event) && hover >= 0 && System.currentTimeMillis() - opened > 250) {
            pick(hover);
            return true;
        }
        return super.keyReleased(event);
    }
}
