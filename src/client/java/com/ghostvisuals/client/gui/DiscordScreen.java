package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.discord.DiscordPresence;
import com.ghostvisuals.client.discord.DiscordText;
import com.ghostvisuals.client.hud.HudStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** What the Discord status says: three lines, words to put in them and a preview. */
public class DiscordScreen extends Screen {

    private static final int INK = 0xFFFAFAFA, SOFT = 0xFFC9CBD1, MUTED = 0xFF9A9DA5;
    private static final int H = 218, FIELD = 31;
    private static final String[] NAMES = {"Heading", "First line", "Second line"};
    private static final String[] SETS = {"Standard", "Server and version", "World and item", "Song"};
    private static final String[][] TEXTS = {DiscordText.STANDARD,
            {"GhostVisuals", "Playing on {server}", "Minecraft {version}"},
            {"GhostVisuals", "In the {dimension}", "Holding {item}"},
            {"GhostVisuals", "Listening to {song}", "Minecraft {version}"}};
    /** In the order of {@link DiscordText#WORDS}. */
    private static final String[] WORDS = {"Server", "Version", "Game type", "Player count", "Dimension", "Held item", "Song", "My nick"};

    private record Chip(float x, float y, float w, Runnable action) {
    }

    private final Screen parent;
    private final EditBox[] boxes = new EditBox[3];
    private final List<Chip> chips = new ArrayList<>();
    private boolean time = DiscordText.time(), button = DiscordText.button();
    private int px, py, w, left, last = 1;

    public DiscordScreen(Screen parent) {
        super(Component.literal(Lang.t("Discord status text")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        w = Math.min(390, width - 8);
        left = (w - 34) * 56 / 100;
        px = (width - w) / 2;
        py = Math.max(2, (height - H) / 2);
        for (int i = 0; i < boxes.length; i++) {
            String typed = boxes[i] != null ? boxes[i].getValue() : DiscordText.line(i);
            EditBox box = new EditBox(font, px + 17, fieldY(i) + 4, left - 10, 10, Component.literal(Lang.t(NAMES[i])));
            box.setMaxLength(DiscordText.MAX);
            box.setBordered(false);
            box.setHint(Component.literal(i == 0 ? "GhostVisuals" : Lang.t("Empty line, not shown")).withColor(0x6E727A));
            box.setValue(typed);
            box.moveCursorToStart(false);
            boxes[i] = addRenderableWidget(box);
        }
    }

    private int fieldY(int i) {
        return py + 40 + i * FIELD;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        DiscordText.set(boxes[0].getValue(), boxes[1].getValue(), boxes[2].getValue(), time, button);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        for (int i = 0; i < boxes.length; i++) if (boxes[i].isFocused()) last = i;
        chips.clear();
        if (Theme.background() != 0) RenderUtils.shadow(ctx, px, py, w, H, 14f, 24, 0x000000, 0.55f);
        HudStyle.surface(ctx, px, py, w, H, 14f, 0xF7131316, 1f);
        text(ctx, Msdf.Face.MEDIUM, Lang.t("Discord status text"), px + 12, py + 13, INK, 15f, w - 80);
        chip(ctx, Lang.t("Done"), px + w - 12 - 44, py + 5, 44, mouseX, mouseY, true, this::onClose);

        for (int i = 0; i < boxes.length; i++) {
            int y = fieldY(i);
            text(ctx, Msdf.Face.MEDIUM, Lang.t(NAMES[i]), px + 12, y - 7, INK, 10f, left);
            if (Theme.background() == 0) MenuDraw.field(ctx, px + 12, y, left, 16f, boxes[i].isFocused());
            else RenderUtils.rounded(ctx, px + 12, y, left, 16f, 5f, boxes[i].isFocused() ? 0x40FFFFFF : 0x22FFFFFF);
        }
        preview(ctx, px + 22 + left, py + 33, w - 34 - left);

        float y = py + 138;
        text(ctx, Msdf.Face.MEDIUM, Lang.t("Ready-made"), px + 12, y - 7, INK, 10f, w - 24);
        row(ctx, SETS, 0, SETS.length, y, mouseX, mouseY, i -> {
            for (int k = 0; k < boxes.length; k++) {
                boxes[k].setValue(TEXTS[i][k]);
                boxes[k].moveCursorToStart(false);
            }
        });
        y = py + 171;
        text(ctx, Msdf.Face.MEDIUM, Lang.t("Insert"), px + 12, y - 7, INK, 10f, w - 24);
        row(ctx, WORDS, 0, WORDS.length, y, mouseX, mouseY, i -> {
            EditBox box = boxes[last];
            setFocused(box);
            box.insertText("{" + DiscordText.WORDS[i] + "}");
        });
        toggle(ctx, "Playing time", time, px + 12, py + H - 14, mouseX, mouseY, () -> time = !time);
        toggle(ctx, "Website button", button, px + 12 + (w - 24) / 2f, py + H - 14, mouseX, mouseY, () -> button = !button);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    /** The card as Discord shows it, with the words already filled in. */
    private void preview(GuiGraphicsExtractor ctx, float x, float y, float cw) {
        DiscordText.Shown s = DiscordText.fill(Minecraft.getInstance(), boxes[0].getValue(), boxes[1].getValue(), boxes[2].getValue(), time, button);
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
        if (!Theme.discordStatus()) {
            text(ctx, Msdf.Face.REGULAR, Lang.t("Discord RPC is off"), x + 1, y + h + 7, 0xFFF5B544, 9f, cw);
        }
    }

    private static void text(GuiGraphicsExtractor ctx, Msdf.Face face, String value, float x, float cy, int color, float size, float room) {
        RenderUtils.textCentered(ctx, face, RenderUtils.clip(Minecraft.getInstance().font, value, room, size / 11f), x, cy, color, size / 11f);
    }

    private interface Pick {
        void at(int i);
    }

    /** Chips as wide as their text, stretched so the row ends at the right edge; the text gets smaller when they do not fit. */
    private void row(GuiGraphicsExtractor ctx, String[] labels, int from, int to, float y, int mx, int my, Pick pick) {
        int n = to - from;
        float gap = 4f, room = w - 24 - gap * (n - 1), all = 0f, size = 9f / 11f;
        for (int i = from; i < to; i++) all += RenderUtils.stringWidth(Msdf.Face.MEDIUM, Lang.t(labels[i])) * size;
        float pad = (room - all) / n;
        if (pad < 6f) {
            size *= (room - 6f * n) / all;
            pad = 6f;
        }
        float x = px + 12;
        for (int i = from; i < to; i++) {
            int at = i;
            String label = Lang.t(labels[i]);
            float cw = RenderUtils.stringWidth(Msdf.Face.MEDIUM, label) * size + pad;
            surface(ctx, x, y, cw, in(mx, my, x, y, cw), false);
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + cw / 2f, y + 8f, INK, size);
            chips.add(new Chip(x, y, cw, () -> pick.at(at)));
            x += cw + gap;
        }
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
