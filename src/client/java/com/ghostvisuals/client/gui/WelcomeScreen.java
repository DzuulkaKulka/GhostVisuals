package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.GhostClient;
import com.ghostvisuals.client.online.GhostOnline;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Shown once to somebody who starts the mod for the first time: how to open it and where the HUD is arranged. */
public class WelcomeScreen extends Screen {
    private static final int INK = 0xFFFAFAFA, TEXT = 0xFFF4F6FC, MUTED = 0xFFD5DAE6;
    private static final int W = 330, H = 208, BUTTON_W = 150, BUTTON_H = 24, KEY_W = 92, KEY_H = 22;

    private final Screen parent;
    private int px, py;
    private boolean listening;

    public WelcomeScreen(Screen parent) {
        super(Component.literal("Welcome to GhostVisuals"));
        this.parent = parent;
    }

    /** The question about the online part has never been answered, so the mod is new here. */
    static boolean pending() {
        return GhostOnline.needsChoice() && !MenuStore.welcomed();
    }

    public static void tick(Minecraft mc) {
        if (mc.level != null || mc.gui.overlay() != null || !pending()) return;
        Screen now = mc.gui.screen();
        if (now instanceof GhostMenuScreen || now != null && now.getClass() == TitleScreen.class) {
            mc.gui.setScreen(new WelcomeScreen(now));
        }
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(2, (height - H) / 2);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        MenuBackground.draw(ctx, width, height, MenuOptions.choice());
        ctx.fill(0, 0, width, height, 0x42030812);
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        RenderUtils.shadow(ctx, px, py, W, H, 17f, 18, 0x030916, .36f);
        if (GlassBackdrop.ready()) {
            Glass.menu(ctx, px, py, W, H, 17f, Glass.tint(.65f), 1f, 18f, 15f);
        } else {
            RenderUtils.rounded(ctx, px, py, W, H, 17f, 0xDC101522);
        }
        RenderUtils.border(ctx, px, py, W, H, 17f, 0x54FFFFFF, .65f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, MenuText.tr("Witaj w GhostVisuals", "Welcome to GhostVisuals"),
                px + W / 2f, py + 21, INK, 15f / 11f);

        row(ctx, 0, Msdf.KEYBOARD, MenuText.tr("Menu moda otwierasz klawiszem", "This key opens the mod menu"),
                listening ? MenuText.tr("Naciśnij nowy klawisz, Esc anuluje", "Press a new key, Esc cancels")
                        : MenuText.tr("Kliknij klawisz obok, żeby go zmienić", "Click the key to change it"), W - 62 - KEY_W - 22);
        row(ctx, 1, Msdf.PANEL, MenuText.tr("Układ HUD: trzy kropki w menu moda", "HUD layout: the three dots in the mod menu"),
                MenuText.tr("Tam przesuwasz i powiększasz to, co widać na ekranie", "Move and resize what you see on the screen"), W - 78);
        row(ctx, 2, Msdf.SPARKLES, MenuText.tr("Prawy przycisk myszy w edytorze HUD", "Right click in the HUD editor"),
                MenuText.tr("Dodaje nowe elementy i otwiera ich opcje", "Adds new elements and opens their options"), W - 78);

        String key = listening ? "..." : GhostClient.guiKeyLabel();
        boolean over = overKey(mouseX, mouseY);
        chip(ctx, keyX(), keyY(), KEY_W, KEY_H, MenuText.fit(Msdf.Face.MEDIUM, key, KEY_W - 12, 1f), over || listening);
        boolean go = overButton(mouseX, mouseY);
        chip(ctx, buttonX(), buttonY(), BUTTON_W, BUTTON_H, MenuText.tr("Jasne, dalej", "Got it"), go);
        if (over || go) ctx.requestCursor(CursorTypes.POINTING_HAND);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private void row(GuiGraphicsExtractor ctx, int i, int icon, String title, String line, float room) {
        float y = py + 40 + i * 41;
        RenderUtils.rounded(ctx, px + 14, y, W - 28, 37, 11f, 0x17FFFFFF);
        RenderUtils.lucide(ctx, icon, px + 34, y + 18.5f, 14f, INK);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, MenuText.fit(Msdf.Face.MEDIUM, title, room, .95f), px + 54, y + 13, TEXT, .95f);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, MenuText.fit(Msdf.Face.REGULAR, line, room, .84f), px + 54, y + 26, MUTED, .84f);
    }

    private static void chip(GuiGraphicsExtractor ctx, float x, float y, float w, float h, String label, boolean hover) {
        if (GlassBackdrop.ready()) Glass.menu(ctx, x, y, w, h, 11f, Glass.tint(.70f), 1f, 12f, 5f);
        RenderUtils.rounded(ctx, x, y, w, h, 11f, hover ? 0x36FFFFFF : 0x17FFFFFF);
        RenderUtils.border(ctx, x, y, w, h, 11f, hover ? 0xBCFFFFFF : 0x60FFFFFF, .65f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + w / 2f, y + h / 2f, INK, 1f);
    }

    private int keyX() {
        return px + W - 14 - KEY_W - 8;
    }

    private int keyY() {
        return py + 40 + (37 - KEY_H) / 2;
    }

    private int buttonX() {
        return px + (W - BUTTON_W) / 2;
    }

    private int buttonY() {
        return py + H - 35;
    }

    private boolean overKey(double mx, double my) {
        return GhostMenuScreen.inside(mx, my, keyX(), keyY(), KEY_W, KEY_H);
    }

    private boolean overButton(double mx, double my) {
        return GhostMenuScreen.inside(mx, my, buttonX(), buttonY(), BUTTON_W, BUTTON_H);
    }

    @Override
    public void onClose() {
        MenuStore.welcome();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() == 0) {
            if (overKey(event.x(), event.y())) {
                MenuDraw.click();
                listening = !listening;
                return true;
            }
            listening = false;
            if (overButton(event.x(), event.y())) {
                MenuDraw.click();
                onClose();
                return true;
            }
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening) {
            if (event.key() != GLFW.GLFW_KEY_ESCAPE) GhostClient.bindGuiKey(event);
            listening = false;
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
