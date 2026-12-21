package com.astravisuals.client.gui;

import com.astravisuals.client.hud.HudStyle;
import com.astravisuals.client.module.modules.visuals.KillEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

/** Takes the player's own Blockbench model for the kill effect. */
public class KillModelScreen extends Screen {

    private static final int INK = 0xFFFAFAFA;
    private static final int MUTED = 0xFF9A9DA5;
    private static final int W = 280, H = 150;

    private final Screen parent;
    private int px, py;
    private boolean polish;
    private String notice = "";

    public KillModelScreen(Screen parent) {
        super(Component.literal("Kill effect model"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(2, (height - H) / 2);
        polish = Minecraft.getInstance().options.languageCode.startsWith("pl");
    }

    private String tr(String pl, String en) {
        return polish ? pl : en;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (com.astravisuals.client.config.ConfigManager.isAutoSave()) com.astravisuals.client.config.ConfigManager.save();
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        RenderUtils.shadow(ctx, px, py, W, H, 14f, 24, 0x000000, 0.55f);
        HudStyle.surface(ctx, px, py, W, H, 14f, 0xF7131316, 1f);
        text(ctx, tr("Własny model", "Your own model"), px + 12, py + 13, INK, 15f);
        button(ctx, tr("Gotowe", "Done"), px + W - 52, py + 6, 44, mouseX, mouseY);

        RenderUtils.rounded(ctx, px + 12, py + 30, W - 24f, 56f, 8f, 0x22FFFFFF);
        centered(ctx, tr("Przeciągnij tu plik .bbmodel", "Drag a .bbmodel file here"), py + 48, INK, 13f);
        centered(ctx, tr("Animacje nazwij run i swing (bez nich też zadziała)", "Animations: run and swing (works without them too)"),
                py + 68, MUTED, 9f);

        String now = KillEffects.usingOwn() ? tr("Teraz: Twój model", "Now: your model") : tr("Teraz: Pniak Łomot", "Now: Pniak Lomot");
        text(ctx, now, px + 12, py + 102, INK, 10f);
        button(ctx, tr("Wróć do Pniaka", "Use the stump"), px + W - 116, py + 94, 104, mouseX, mouseY);
        text(ctx, RenderUtils.clip(font, notice, W - 24f, 9f / 11f), px + 12, py + H - 14, MUTED, 9f);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private void centered(GuiGraphicsExtractor ctx, String value, float cy, int color, float size) {
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, value, px + W / 2f, cy, color, size / 11f);
    }

    private static void text(GuiGraphicsExtractor ctx, String value, float x, float cy, int color, float size) {
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, value, x, cy, color, size / 11f);
    }

    private static void button(GuiGraphicsExtractor ctx, String label, int x, int y, int w, int mx, int my) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + 17;
        RenderUtils.rounded(ctx, x, y, w, 17f, 5f, over ? 0x55FFFFFF : 0x1CFFFFFF);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + w / 2f, y + 8.5f, INK, 10f / 11f);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        Path file = files.get(0);
        if (!file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".bbmodel")) {
            notice = tr("To musi być plik .bbmodel", "That has to be a .bbmodel file");
            return;
        }
        try {
            KillEffects.importModel(file);
            notice = tr("Model ustawiony", "Model set");
        } catch (Exception e) {
            notice = tr("Nie wczytałem: ", "Could not load: ") + e.getMessage();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            if (mx >= px + W - 52 && mx < px + W - 8 && my >= py + 6 && my < py + 23) {
                onClose();
                return true;
            }
            if (mx >= px + W - 116 && mx < px + W - 12 && my >= py + 94 && my < py + 111) {
                KillEffects.useBuiltIn();
                notice = "";
                return true;
            }
        }
        return super.mouseClicked(event, consumed);
    }
}
