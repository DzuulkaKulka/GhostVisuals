package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.hud.HudStyle;
import com.ghostvisuals.client.module.modules.player.HitSounds;
import com.ghostvisuals.client.sound.CustomSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Where links to your own .ogg hit sounds are pasted. */
public class HitSoundsScreen extends Screen {

    private static final int INK = 0xFFFAFAFA;
    private static final int MUTED = 0xFF9A9DA5;
    private static final int W = 330, H = 220, ROW = 42;
    private static final String[] NAMES = {"Normal hit", "Crit", "Sweep", "Kill"};

    private final Screen parent;
    private final EditBox[] boxes = new EditBox[4];
    private int px, py;

    public HitSoundsScreen(Screen parent) {
        super(Component.literal(Lang.t("Hit Sounds")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(2, (height - H) / 2);
        CustomSounds.ensureLoaded();
        for (int i = 0; i < NAMES.length; i++) {
            EditBox box = new EditBox(font, px + 17, rowY(i) + 4, 196, 10, Component.literal(Lang.t(NAMES[i])));
            box.setMaxLength(1024);
            box.setBordered(false);
            box.setHint(Component.literal(Lang.t("Paste a link to an .ogg file")).withColor(0x6E727A));
            box.setValue(boxes[i] != null ? boxes[i].getValue() : CustomSounds.link(i));
            box.moveCursorToStart(false);
            boxes[i] = addRenderableWidget(box);
        }
    }

    private int rowY(int i) {
        return py + 40 + i * ROW;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (com.ghostvisuals.client.config.ConfigManager.isAutoSave()) com.ghostvisuals.client.config.ConfigManager.save();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (Theme.background() != 0) RenderUtils.shadow(ctx, px, py, W, H, 14f, 24, 0x000000, 0.55f);
        HudStyle.surface(ctx, px, py, W, H, 14f, 0xF7131316, 1f);
        text(ctx, Lang.t("Custom hit sounds"), px + 12, py + 13, INK, 15f);
        button(ctx, Lang.t("Done"), px + W - 48, py + 6, 40, mouseX, mouseY, true);
        for (int i = 0; i < NAMES.length; i++) {
            int y = rowY(i);
            text(ctx, Lang.t(NAMES[i]), px + 12, y - 7, INK, 10f);
            text(ctx, RenderUtils.clip(font, CustomSounds.status(i), 200f, 9f / 11f), px + 76, y - 7, MUTED, 9f);
            if (Theme.background() == 0) {
                MenuDraw.field(ctx, px + 12, y, 206f, 16f, boxes[i].isFocused());
            } else {
                RenderUtils.rounded(ctx, px + 12, y, 206f, 16f, 5f, boxes[i].isFocused() ? 0x40FFFFFF : 0x22FFFFFF);
            }
            button(ctx, Lang.t("Apply"), px + 222, y, 48, mouseX, mouseY, false);
            button(ctx, "Test", px + 274, y, 44, mouseX, mouseY, false);
        }
        text(ctx, Lang.t("Discord, GitHub or any direct link. Ogg Vorbis, up to 2 MB."), px + 12, py + H - 10, MUTED, 9f);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private static void text(GuiGraphicsExtractor ctx, String value, float x, float cy, int color, float size) {
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, value, x, cy, color, size / 11f);
    }

    private static void button(GuiGraphicsExtractor ctx, String label, int x, int y, int w, int mx, int my, boolean primary) {
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, x, y, w, 16f, 5f, in(mx, my, x, y, w, 16) ? 1f : 0f, primary ? 1f : 0f, 1f);
        } else {
            RenderUtils.rounded(ctx, x, y, w, 16f, 5f, in(mx, my, x, y, w, 16) ? 0x48FFFFFF : 0x1CFFFFFF);
        }
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + w / 2f, y + 8f, INK, 10f / 11f);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void apply(int slot) {
        boolean any = !boxes[slot].getValue().isBlank();
        CustomSounds.set(slot, boxes[slot].getValue(), () -> Minecraft.getInstance().execute(() -> {
            HitSounds.useCustom(slot);
            HitSounds.test(slot);
        }));
        if (!any) boxes[slot].setValue("");
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            if (in(mx, my, px + W - 48, py + 6, 40, 16)) {
                onClose();
                return true;
            }
            for (int i = 0; i < NAMES.length; i++) {
                if (in(mx, my, px + 222, rowY(i), 48, 16)) {
                    apply(i);
                    return true;
                }
                if (in(mx, my, px + 274, rowY(i), 44, 16)) {
                    HitSounds.test(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            for (int i = 0; i < NAMES.length; i++) {
                if (boxes[i].isFocused()) {
                    apply(i);
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }
}
