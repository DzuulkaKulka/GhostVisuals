package com.astravisuals.client.gui;

import com.astravisuals.client.cosmetics.Cosmetics;
import com.astravisuals.client.hud.HudStyle;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.glfw.GLFW;

/** Picks the client-side skin and cape. */
public class WardrobeScreen extends Screen {

    private static final int INK = 0xFFFAFAFA;
    private static final int MUTED = 0xFF9A9DA5;
    private static final int W = 340, H = 236;
    private static final int LEFT = 96, COLS = 8, TILE_W = 20, TILE_H = 30, STEP_X = 27, STEP_Y = 34;
    private static final int FW = 144;

    /** Stays on the tab used last. */
    private static boolean capeTab;

    private final Screen parent;
    private EditBox skinBox, capeBox;
    private int px, py, rx;
    private boolean polish;
    private String notice = "";

    public WardrobeScreen(Screen parent) {
        super(Component.literal("Wardrobe"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(2, (height - H) / 2);
        rx = px + LEFT + 12;
        polish = Minecraft.getInstance().options.languageCode.startsWith("pl");
        Cosmetics.ensureLoaded();

        String cape = Cosmetics.capeSource();
        skinBox = box(rx, py + 76, tr("Nick gracza", "Player name"), skinBox, typed(Cosmetics.skinSource()));
        capeBox = box(rx, py + 184, tr("Nick gracza", "Player name"), capeBox,
                typed(cape));
        showTab(capeTab);

        PlayerSkinWidget preview = new PlayerSkinWidget(60, 120, Minecraft.getInstance().getEntityModels(), this::previewSkin);
        preview.setX(px + 18);
        preview.setY(py + 56);
        addRenderableWidget(preview);
    }

    /** Only player names belong in the text field; presets and files are stored under internal names. */
    private static String typed(String source) {
        return source.matches("[A-Za-z0-9_]{1,16}") && !source.equals(Cosmetics.NO_CAPE) ? source : "";
    }

    private String tr(String pl, String en) {
        return polish ? pl : en;
    }

    private void showTab(boolean cape) {
        capeTab = cape;
        skinBox.visible = !cape;
        capeBox.visible = cape;
        setFocused(null);
        skinBox.setFocused(false);
        capeBox.setFocused(false);
    }

    private EditBox box(int x, int y, String hint, EditBox old, String value) {
        EditBox box = new EditBox(font, x + 5, y + 5, FW - 10, 10, Component.literal(hint));
        box.setMaxLength(16);
        box.setBordered(false);
        box.setHint(Component.literal(hint).withColor(0x8A8E96));
        box.setValue(old != null ? old.getValue() : value);
        box.moveCursorToStart(false);
        return addRenderableWidget(box);
    }

    private PlayerSkin previewSkin() {
        Minecraft mc = Minecraft.getInstance();
        PlayerSkin base = mc.player != null ? mc.player.getSkin() : DefaultPlayerSkin.get(mc.getUser().getProfileId());
        return Cosmetics.apply(base);
    }

    private static void enable() {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module.getName().equals("SkinChanger")) module.setEnabled(true);
        }
    }

    private static boolean enabled() {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module.getName().equals("SkinChanger")) return module.isEnabled();
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (com.astravisuals.client.config.ConfigManager.isAutoSave()) com.astravisuals.client.config.ConfigManager.save();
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
        text(ctx, tr("Szafa", "Wardrobe"), px + 12, py + 13, INK, 15f);
        text(ctx, tr("Widzisz to tylko Ty", "Only you see it"), px + 82, py + 13, MUTED, 9f);
        button(ctx, tr("Gotowe", "Done"), px + W - 52, py + 6, 44, mouseX, mouseY, Theme.background() == 0);

        button(ctx, "Skin", rx, py + 28, 104, mouseX, mouseY, !capeTab);
        button(ctx, tr("Peleryna", "Cape"), rx + 108, py + 28, 104, mouseX, mouseY, capeTab);
        RenderUtils.rounded(ctx, capeTab ? rx + 108 : rx, py + 46, 104f, 2f, 1f, Theme.highlight());

        String hovered = null;
        if (!capeTab) {
            text(ctx, tr("Czyj skin chcesz mieć?", "Whose skin do you want?"), rx, py + 64, INK, 11f);
            field(ctx, rx, py + 76, FW, skinBox.isFocused());
            folder(ctx, rx + FW + 4, py + 76, mouseX, mouseY);
            button(ctx, tr("Ustaw", "Apply"), rx + FW + 28, py + 76, 40, mouseX, mouseY, false);
            text(ctx, tr("1. Wpisz nick gracza.", "1. Type a player name."), rx, py + 104, MUTED, 9f);
            text(ctx, tr("2. Kliknij Ustaw (albo Enter).", "2. Click Apply (or press Enter)."), rx, py + 115, MUTED, 9f);
            text(ctx, tr("Masz plik .png? Kliknij folder albo go przeciągnij.", "Got a .png? Click the folder or drag it here."), rx, py + 126, MUTED, 9f);
            String[] models = polish ? new String[]{"Ręce: auto", "Ręce: grube", "Ręce: cienkie"}
                    : new String[]{"Arms: auto", "Arms: wide", "Arms: slim"};
            button(ctx, models[Cosmetics.model()], rx, py + 144, 104, mouseX, mouseY, false);
            button(ctx, tr("Wróć do mojego", "Back to mine"), rx + 108, py + 144, 104, mouseX, mouseY, Cosmetics.skinSource().isEmpty());
        } else {
            text(ctx, tr("Kliknij pelerynę:", "Click a cape:"), rx, py + 58, INK, 11f);
            for (int i = 0; i < Cosmetics.PRESETS.size(); i++) {
                Cosmetics.Preset preset = Cosmetics.PRESETS.get(i);
                int x = tileX(i), y = tileY(i);
                boolean over = in(mouseX, mouseY, x, y, TILE_W, TILE_H);
                boolean selected = Cosmetics.isSelected(preset);
                if (Theme.background() == 0) {
                    Glass.solidCard(ctx, x - 2f, y - 2f, TILE_W + 4f, TILE_H + 4f, 4f,
                            over ? 1f : 0f, selected ? 1f : 0f, 1f);
                    if (selected) RenderUtils.border(ctx, x - 2f, y - 2f, TILE_W + 4f, TILE_H + 4f,
                            4f, Theme.highlight(), 1.5f);
                } else if (selected || over) {
                    RenderUtils.rounded(ctx, x - 2f, y - 2f, TILE_W + 4f, TILE_H + 4f, 4f,
                            selected ? Theme.highlight() : 0x55FFFFFF);
                }
                Identifier texture = Cosmetics.presetTexture(preset);
                if (texture != null) cape(ctx, texture, x, y, TILE_W, TILE_H);
                else RenderUtils.rounded(ctx, x, y, TILE_W, TILE_H, 3f, 0x22FFFFFF);
                if (over) hovered = preset.name();
            }
            text(ctx, tr("Albo: nick, folder lub przeciągnij plik .png", "Or: a name, the folder, or drop a .png"),
                    rx, py + 177, MUTED, 9f);
            field(ctx, rx, py + 184, FW, capeBox.isFocused());
            folder(ctx, rx + FW + 4, py + 184, mouseX, mouseY);
            button(ctx, tr("Ustaw", "Apply"), rx + FW + 28, py + 184, 40, mouseX, mouseY, false);
            button(ctx, tr("Moja", "Mine"), rx, py + 203, 52, mouseX, mouseY, Cosmetics.capeSource().isEmpty());
            button(ctx, tr("Bez", "None"), rx + 56, py + 203, 52, mouseX, mouseY, Cosmetics.capeSource().equals(Cosmetics.NO_CAPE));
            button(ctx, tr("Otwórz SkinMC", "Open SkinMC"), rx + 112, py + 203, 100, mouseX, mouseY, false);
        }

        // cape preview under the model
        Identifier current = Cosmetics.capeTexture();
        if (current != null) cape(ctx, current, px + 33, py + 178, 30, 48);

        String status = hovered != null ? hovered : !notice.isEmpty() ? notice
                : enabled() ? Cosmetics.status() : tr("Kliknij coś, a włączy się samo", "Pick something to switch it on");
        text(ctx, RenderUtils.clip(font, status, W - 24f, 9f / 11f), px + 12, py + H - 8, INK, 9f);

        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private static void cape(GuiGraphicsExtractor ctx, Identifier texture, int x, int y, int w, int h) {
        ctx.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 1f, 1f, w, h, 10, 16, 64, 32);
    }

    private int tileX(int i) {
        return rx + 2 + (i % COLS) * STEP_X;
    }

    private int tileY(int i) {
        return py + 68 + (i / COLS) * STEP_Y;
    }

    private static void text(GuiGraphicsExtractor ctx, String value, float x, float cy, int color, float size) {
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, value, x, cy, color, size / 11f);
    }

    private static void field(GuiGraphicsExtractor ctx, int x, int y, int w, boolean focused) {
        if (Theme.background() == 0) {
            MenuDraw.field(ctx, x, y, w, 18f, focused);
        } else {
            RenderUtils.rounded(ctx, x, y, w, 18f, 5f, focused ? 0x48FFFFFF : 0x2CFFFFFF);
        }
    }

    private static void button(GuiGraphicsExtractor ctx, String label, int x, int y, int w, int mx, int my, boolean on) {
        int h = 17;
        boolean over = in(mx, my, x, y, w, h);
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, x, y, w, h, 5f, over ? 1f : 0f, on ? 1f : 0f, 1f);
        } else {
            RenderUtils.rounded(ctx, x, y, w, h, 5f, over ? 0x55FFFFFF : on ? 0x44FFFFFF : 0x1CFFFFFF);
        }
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + w / 2f, y + h / 2f, INK, 10f / 11f);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void applySkin() {
        notice = "";
        enable();
        Cosmetics.setSkin(skinBox.getValue());
    }

    private void applyCape() {
        notice = "";
        enable();
        Cosmetics.setCape(capeBox.getValue());
    }

    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> files) {
        if (!files.isEmpty()) useFile(files.get(0), capeTab);
    }

    private void useFile(java.nio.file.Path file, boolean asCape) {
        try {
            String source = Cosmetics.importFile(file);
            notice = "";
            enable();
            if (asCape) {
                capeBox.setValue("");
                Cosmetics.setCape(source);
            } else {
                skinBox.setValue("");
                Cosmetics.setSkin(source);
            }
        } catch (java.io.IOException e) {
            notice = tr("To nie jest dobry obrazek PNG", "That is not a usable PNG picture");
        }
    }

    private static volatile boolean picking;

    /** The system's "open file" window; it blocks, so it gets its own thread. */
    private void pickFile() {
        if (picking) return;
        picking = true;
        boolean asCape = capeTab;
        String title = tr("Wybierz plik PNG", "Choose a PNG file");
        String start = System.getProperty("user.home") + java.io.File.separator + "Downloads" + java.io.File.separator;
        Thread thread = new Thread(() -> {
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.PointerBuffer filter = stack.mallocPointer(1);
                filter.put(stack.UTF8("*.png")).flip();
                String picked = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(title, start, filter, "PNG", false);
                if (picked != null) {
                    Minecraft.getInstance().execute(() -> useFile(java.nio.file.Path.of(picked), asCape));
                }
            } finally {
                picking = false;
            }
        }, "ghostvisuals-file-dialog");
        thread.setDaemon(true);
        thread.start();
    }

    private static void folder(GuiGraphicsExtractor ctx, int x, int y, int mx, int my) {
        button(ctx, "", x, y, 20, mx, my, false);
        RenderUtils.lucide(ctx, Msdf.FOLDER, x + 10f, y + 8.5f, 11f, INK);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            if (in(mx, my, px + W - 52, py + 6, 44, 17)) {
                onClose();
                return true;
            }
            if (in(mx, my, rx, py + 28, 104, 17) || in(mx, my, rx + 108, py + 28, 104, 17)) {
                notice = "";
                showTab(mx >= rx + 108);
                return true;
            }
            if (!capeTab) {
                if (in(mx, my, rx + FW + 4, py + 76, 20, 17)) {
                    pickFile();
                    return true;
                }
                if (in(mx, my, rx + FW + 28, py + 76, 40, 17)) {
                    applySkin();
                    return true;
                }
                if (in(mx, my, rx, py + 144, 104, 17)) {
                    enable();
                    Cosmetics.cycleModel();
                    return true;
                }
                if (in(mx, my, rx + 108, py + 144, 104, 17)) {
                    notice = "";
                    skinBox.setValue("");
                    Cosmetics.setSkin("");
                    return true;
                }
            } else {
                for (int i = 0; i < Cosmetics.PRESETS.size(); i++) {
                    if (in(mx, my, tileX(i), tileY(i), TILE_W, TILE_H)) {
                        notice = "";
                        enable();
                        Cosmetics.setCape(Cosmetics.PRESETS.get(i));
                        return true;
                    }
                }
                if (in(mx, my, rx + FW + 4, py + 184, 20, 17)) {
                    pickFile();
                    return true;
                }
                if (in(mx, my, rx + FW + 28, py + 184, 40, 17)) {
                    applyCape();
                    return true;
                }
                if (in(mx, my, rx, py + 203, 52, 17)) {
                    notice = "";
                    capeBox.setValue("");
                    Cosmetics.setCape("");
                    return true;
                }
                if (in(mx, my, rx + 56, py + 203, 52, 17)) {
                    notice = "";
                    enable();
                    capeBox.setValue("");
                    Cosmetics.setCape(Cosmetics.NO_CAPE);
                    return true;
                }
                if (in(mx, my, rx + 112, py + 203, 100, 17)) {
                    net.minecraft.util.Util.getPlatform().openUri("https://skinmc.net/capes");
                    notice = tr("Pobierz PNG i przeciągnij go tutaj", "Download the PNG and drag it here");
                    return true;
                }
            }
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            if (skinBox.isFocused()) {
                applySkin();
                return true;
            }
            if (capeBox.isFocused()) {
                applyCape();
                return true;
            }
        }
        return super.keyPressed(event);
    }
}
