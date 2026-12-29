package com.ghostvisuals.client.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.List;

/**
 * The pause menu in the look of the main menu. The game's own pause screen stays behind it, never drawn: its buttons
 * do the work, so leaving a world, LAN, reports, server links and buttons of other mods act exactly as usual.
 */
public final class GhostPauseScreen extends GhostMenuScreen {
    private static final float ROW = 20f;

    private final PauseScreen game;
    /** The rest of the game's buttons, shown as two columns in the card on the right. */
    private final List<Entry> more = new ArrayList<>();
    private final List<Float> warm = new ArrayList<>();

    GhostPauseScreen(PauseScreen game) {
        super("GhostVisuals pause");
        this.game = game;
    }

    static boolean possible(PauseScreen screen) {
        Minecraft mc = Minecraft.getInstance();
        return MenuOptions.enabled() && !mc.isDemo() && mc.player != null && screen.showsPauseMenu();
    }

    static net.minecraft.client.gui.screens.Screen swap(PauseScreen screen) {
        return possible(screen) && !MenuStore.classicPause() ? new GhostPauseScreen(screen) : screen;
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        polish = com.ghostvisuals.client.Lang.polish();
        com.ghostvisuals.client.hud.MediaBridge.get().start();
        //#if 26.2 1.21.11
        game.init(width, height);
        //#else
        //$ game.init(mc, width, height);
        //#endif
        entries.clear();
        more.clear();
        warm.clear();
        Entry options = new Entry(tr("Opcje", "Options"), true, () -> mc.gui.setScreen(new OptionsScreen(this, mc.options, false)));
        Entry leave = null;
        for (var child : game.children()) {
            if (!(child instanceof Button button) || !button.visible) continue;
            String key = button.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
            if (key.equals("menu.returnToGame") || key.equals("menu.options")) continue;
            String label = label(key, button.getMessage().getString().strip());
            if (label.isEmpty()) continue;
            Entry entry = new Entry(label, button.active, () -> press(button));
            if (key.equals("menu.disconnect") || key.equals("menu.returnToMenu")) leave = entry;
            else {
                more.add(entry);
                warm.add(0f);
            }
        }
        entries.add(new Entry(tr("Wróć do gry", "Back to game"), true, this::onClose));
        entries.add(new Entry("GhostVisuals", true, () -> mc.gui.setScreen(new ClickGuiScreen())));
        if (com.ghostvisuals.client.hud.HudManager.get() != null) {
            entries.add(new Entry(tr("Edytor HUD", "HUD editor"), true, () -> mc.gui.setScreen(new HudEditorScreen(this))));
        }
        entries.add(options);
        if (leave != null) entries.add(leave);
    }

    private static void press(Button button) {
        //#if 26.2 1.21.11
        button.onPress(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0));
        //#else
        //$ button.onPress();
        //#endif
    }

    /** Our words for the game's buttons, so the menu does not mix two languages. */
    private String label(String key, String fallback) {
        return switch (key) {
            case "menu.returnToMenu" -> tr("Zapisz i wyjdź", "Save and quit");
            case "menu.disconnect" -> tr("Rozłącz", "Disconnect");
            case "gui.advancements" -> tr("Postępy", "Advancements");
            case "gui.stats" -> tr("Statystyki", "Statistics");
            case "menu.sendFeedback", "menu.feedback" -> tr("Opinie", "Feedback");
            case "menu.reportBugs" -> tr("Zgłoś błąd", "Report a bug");
            case "menu.shareToLan" -> tr("Otwórz na LAN", "Open to LAN");
            case "gui.friends.open" -> tr("Znajomi", "Friends");
            case "menu.playerReporting" -> tr("Zgłoś gracza", "Report a player");
            case "menu.server_links" -> tr("Linki serwera", "Server links");
            case "menu.multiplayerOptions.button" -> tr("Gra wieloosobowa", "Multiplayer");
            default -> fallback;
        };
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x4A000000);
        shade(ctx);
        // everything from here on sits above the copy of the world that the glass looks through
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    private float cardH() {
        return 24f + (more.size() + 1) / 2 * ROW + 6f;
    }

    private float cardY() {
        boolean song = com.ghostvisuals.client.hud.MediaBridge.get().hasSession();
        return (song ? vh - CARD_H - 32 - 8 : vh - 32) - cardH();
    }

    private int moreAt(double mx, double my) {
        float x = vw - CARD_W - 20 + 5, y = cardY() + 24f, half = (CARD_W - 10) / 2f;
        if (mx < x || mx >= x + half * 2f || my < y) return -1;
        int i = (int) ((my - y) / ROW) * 2 + (mx >= x + half ? 1 : 0);
        return i < more.size() ? i : -1;
    }

    private String classicLabel() {
        return tr("Zwykłe menu pauzy", "Classic pause menu");
    }

    private float classicWidth() {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, classicLabel()) * .8f + 26f;
    }

    @Override
    void extras(GuiGraphicsExtractor ctx, double mx, double my, float intro, float ease) {
        float x = LEFT - 13, y = vh - 34;
        boolean over = inside(mx, my, x, y, classicWidth(), 21);
        glass(ctx, x, y, classicWidth(), 21, 10.5f, intro);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, classicLabel(), x + classicWidth() / 2f, y + 10.5f,
                white((over ? 1f : .8f) * intro), .8f);
        if (over) ctx.requestCursor(CursorTypes.POINTING_HAND);
        if (more.isEmpty()) return;

        float cx = vw - CARD_W - 20, cy = cardY(), half = (CARD_W - 10) / 2f;
        glass(ctx, cx, cy, CARD_W, cardH(), 16f, intro);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, tr("Więcej", "More"), cx + 12, cy + 13f, white(.6f * intro), .74f);
        int hover = moreAt(mx, my);
        for (int i = 0; i < more.size(); i++) {
            Entry e = more.get(i);
            float rx = cx + 5 + i % 2 * half, ry = cy + 24f + i / 2 * ROW;
            float w = warm.get(i) + ((i == hover && e.active() ? 1f : 0f) - warm.get(i)) * ease;
            warm.set(i, w);
            if (w > .02f) RenderUtils.rounded(ctx, rx, ry, half, ROW, 9f, white(.14f * w * intro));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, fit(e.label(), half - 14, .82f), rx + 7, ry + ROW / 2f,
                    white((e.active() ? .82f + .18f * w : .28f) * intro), .82f);
        }
        if (hover >= 0 && more.get(hover).active()) ctx.requestCursor(CursorTypes.POINTING_HAND);
    }

    @Override
    boolean clickExtras(double mx, double my) {
        if (inside(mx, my, LEFT - 13, vh - 34, classicWidth(), 21)) {
            click();
            MenuStore.classicPause(true);
            Minecraft.getInstance().gui.setScreen(new PauseScreen(true));
            return true;
        }
        int i = more.isEmpty() ? -1 : moreAt(mx, my);
        if (i < 0 || !more.get(i).active()) return false;
        click();
        more.get(i).action().run();
        return true;
    }

    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        // the world is the background here
    }

    /** The hidden screen closes itself, so that it also lets go of what it listens to. */
    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        game.onClose();
        if (mc.gui.screen() == this) mc.gui.setScreen(null);
        mc.mouseHandler.grabMouse();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
