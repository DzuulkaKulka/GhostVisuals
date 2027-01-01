package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.discord.DiscordPresence;
import com.ghostvisuals.client.discord.DiscordText;
import com.ghostvisuals.client.hud.HudStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** What the Discord status says: both lines picked from a ready list, and a preview. Nothing can be typed here on purpose. */
public class DiscordScreen extends Screen {

    private static final int INK = 0xFFFAFAFA, SOFT = 0xFFC9CBD1, MUTED = 0xFF9A9DA5;
    private static final int H = 202, ROW = 17;
    /** In the order of {@link DiscordText#LINES}. */
    private static final String[] NAMES = {"Minecraft visuals", "Singleplayer / Multiplayer", "Playing on (server)", "Minecraft (version)",
            "Players online: (number)", "In the (dimension)", "Holding (item)", "Listening to (song)", "Nothing"};

    private record Chip(float x, float y, float w, Runnable action) {
    }

    private final Screen parent;
    private final List<Chip> chips = new ArrayList<>();
    private boolean time = DiscordText.time(), button = DiscordText.button();
    private final String[] lines = {DiscordText.line(0), DiscordText.line(1)};
    private int px, py, w;

    public DiscordScreen(Screen parent) {
        super(Component.literal(Lang.t("Discord status text")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        w = Math.min(390, width - 8);
        px = (width - w) / 2;
        py = Math.max(2, (height - H) / 2);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        DiscordText.set(lines[0], lines[1], time, button);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        chips.clear();
        if (Theme.background() != 0) RenderUtils.shadow(ctx, px, py, w, H, 14f, 24, 0x000000, 0.55f);
        HudStyle.surface(ctx, px, py, w, H, 14f, 0xF7131316, 1f);
        text(ctx, Msdf.Face.MEDIUM, Lang.t("Discord status text"), px + 12, py + 13, INK, 15f, w - 80);
        chip(ctx, Lang.t("Done"), px + w - 12 - 44, py + 5, 44, mouseX, mouseY, true, this::onClose);

        float cw = (w - 40) * 0.3f, right = px + 28 + 2 * cw, room = w - 40 - 2 * cw;
        for (int i = 0; i < lines.length; i++) {
            float x = px + 12 + i * (cw + 8);
            text(ctx, Msdf.Face.MEDIUM, Lang.t(i == 0 ? "First line" : "Second line"), x, py + 32, INK, 10f, cw);
            for (int k = 0; k < NAMES.length; k++) option(ctx, i, k, x, py + 40 + k * ROW, cw, mouseX, mouseY);
        }
        preview(ctx, right, py + 40, room);
        toggle(ctx, "Playing time", time, right, py + 146, mouseX, mouseY, () -> time = !time);
        toggle(ctx, "Website button", button, right, py + 164, mouseX, mouseY, () -> button = !button);
        if (!Theme.discordStatus()) text(ctx, Msdf.Face.REGULAR, Lang.t("Discord RPC is off"), right, py + 184, 0xFFF5B544, 9f, room);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    /** The card as Discord shows it, with the words already filled in. */
    private void preview(GuiGraphicsExtractor ctx, float x, float y, float cw) {
        DiscordText.Shown s = DiscordText.fill(Minecraft.getInstance(), lines[0], lines[1], time, button);
        float h = 89f;
        RenderUtils.rounded(ctx, x, y, cw, h, 9f, 0xFF232428);
        text(ctx, Msdf.Face.MEDIUM, Lang.t("Preview"), x + 9, y + 10, MUTED, 9f, cw - 18);
        RenderUtils.rounded(ctx, x + 9, y + 20, 34, 34, 6f, 0xFF111216);
        GhostMark.small(ctx, x + 26, y + 37, 30f, 1f);
        float tx = x + 50, room = cw - 58, ty = y + 24;
        text(ctx, Msdf.Face.MEDIUM, s.name(), tx, ty, INK, 11f, room);
        if (!s.first().isEmpty()) text(ctx, Msdf.Face.REGULAR, s.first(), tx, ty += 11, SOFT, 9.5f, room);
        if (!s.second().isEmpty()) text(ctx, Msdf.Face.REGULAR, s.second(), tx, ty += 11, SOFT, 9.5f, room);
        if (time) {
            long t = Math.max(0, DiscordPresence.played());
            String clock = t >= 3600 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
                    : String.format(java.util.Locale.ROOT, "%d:%02d", t / 60, t % 60);
            text(ctx, Msdf.Face.REGULAR, clock, tx, ty + 11, Theme.ONLINE_GREEN, 9.5f, room);
        }
        if (button) {
            RenderUtils.rounded(ctx, x + 9, y + 70, cw - 18, 14f, 4f, 0xFF3F4147);
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "Get GhostVisuals", x + cw / 2f, y + 77, INK, 9f / 11f);
        }
    }

    private static void text(GuiGraphicsExtractor ctx, Msdf.Face face, String value, float x, float cy, int color, float size, float room) {
        RenderUtils.textCentered(ctx, face, RenderUtils.clip(Minecraft.getInstance().font, value, room, size / 11f), x, cy, color, size / 11f);
    }

    /** One ready line of the list; the picked one is lit. */
    private void option(GuiGraphicsExtractor ctx, int line, int k, float x, float y, float cw, int mx, int my) {
        boolean on = lines[line].equals(DiscordText.LINES[k]), over = in(mx, my, x, y, cw);
        if (on || over) RenderUtils.rounded(ctx, x, y, cw, 15f, 5f, on ? Theme.highlight() : 0x1CFFFFFF);
        int ink = !on ? over ? INK : SOFT : Theme.isMono() ? 0xFF171717 : Theme.onAccent();
        String label = Lang.t(NAMES[k]);
        float size = Math.min(9.5f / 11f, (cw - 12f) / RenderUtils.stringWidth(Msdf.Face.MEDIUM, label));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, label, x + 6f, y + 7.5f, ink, size);
        chips.add(new Chip(x, y, cw, () -> lines[line] = DiscordText.LINES[k]));
    }

    private void chip(GuiGraphicsExtractor ctx, String label, float x, float y, float cw, int mx, int my, boolean primary, Runnable action) {
        surface(ctx, x, y, cw, in(mx, my, x, y, cw), primary);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + cw / 2f, y + 8f, INK, 10f / 11f);
        chips.add(new Chip(x, y, cw, action));
    }

    private static void surface(GuiGraphicsExtractor ctx, float x, float y, float cw, boolean over, boolean primary) {
        if (Theme.background() == 0) Glass.solidCard(ctx, x, y, cw, 16f, 5f, over ? 1f : 0f, primary ? 1f : 0f, 1f);
        else RenderUtils.rounded(ctx, x, y, cw, 16f, 5f, over ? 0x48FFFFFF : 0x1CFFFFFF);
    }

    private void toggle(GuiGraphicsExtractor ctx, String label, boolean on, float x, float cy, int mx, int my, Runnable action) {
        float cw = 28f + RenderUtils.stringWidth(Msdf.Face.MEDIUM, Lang.t(label)) * 10f / 11f;
        boolean over = in(mx, my, x, cy - 8f, cw);
        RenderUtils.rounded(ctx, x, cy - 6f, 21f, 12f, 6f, on ? Theme.highlight() : over ? 0x50FFFFFF : 0x30FFFFFF);
        RenderUtils.dot(ctx, on ? x + 15f : x + 6f, cy, 4.2f, on ? (Theme.isMono() ? 0xFF171717 : Theme.onAccent()) : INK);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t(label), x + 27f, cy, over ? INK : SOFT, 10f / 11f);
        chips.add(new Chip(x, cy - 8f, cw, action));
    }

    private static boolean in(double mx, double my, float x, float y, float cw) {
        return mx >= x && mx < x + cw && my >= y && my < y + 16f;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() == 0) {
            for (Chip c : List.copyOf(chips)) {
                if (!in(event.x(), event.y(), c.x, c.y, c.w)) continue;
                MenuDraw.click();
                c.action.run();
                return true;
            }
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
