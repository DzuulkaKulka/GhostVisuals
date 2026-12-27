package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.hud.HudStyle;
import com.ghostvisuals.client.module.modules.player.NameChanger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Where the Name Changer's nick is typed. */
public class NameChangerScreen extends Screen {

    private static final int INK = 0xFFFAFAFA;
    private static final int MUTED = 0xFF9A9DA5;
    private static final int W = 240, H = 84;

    private final Screen parent;
    private EditBox box;
    private int px, py;

    public NameChangerScreen(Screen parent) {
        super(Component.literal("Name Changer"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = (height - H) / 2;
        String typed = box != null ? box.getValue() : NameChanger.nick();
        box = new EditBox(font, px + 17, py + 34, 140, 10, Component.literal("Nick"));
        box.setMaxLength(16);
        box.setBordered(false);
        box.setValue(typed);
        addRenderableWidget(box);
        setInitialFocus(box);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private void save() {
        NameChanger.setNick(box.getValue().trim());
        onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (Theme.background() != 0) RenderUtils.shadow(ctx, px, py, W, H, 14f, 24, 0x000000, 0.55f);
        HudStyle.surface(ctx, px, py, W, H, 14f, 0xF7131316, 1f);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, "Name Changer", px + 12, py + 14, INK, 15f / 11f);
        if (Theme.background() == 0) {
            MenuDraw.field(ctx, px + 12, py + 30, 150f, 16f, box.isFocused());
        } else {
            RenderUtils.rounded(ctx, px + 12, py + 30, 150f, 16f, 5f, 0x30FFFFFF);
        }
        boolean over = mouseX >= px + 170 && mouseX < px + 228 && mouseY >= py + 30 && mouseY < py + 46;
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, px + 170, py + 30, 58f, 16f, 5f, over ? 1f : 0f, 1f, 1f);
        } else {
            RenderUtils.rounded(ctx, px + 170, py + 30, 58f, 16f, 5f, over ? 0x48FFFFFF : 0x1CFFFFFF);
        }
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t("Save"), px + 199f, py + 38f, INK, 10f / 11f);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Letters, numbers and _ only. Only you see it."),
                px + 12, py + 66, MUTED, 9f / 11f);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0 && mx >= px + 170 && mx < px + 228 && my >= py + 30 && my < py + 46) {
            save();
            return true;
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            save();
            return true;
        }
        return super.keyPressed(event);
    }
}
