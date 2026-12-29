package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.online.GhostOnline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Asked once, in the main menu: may the mod talk to the website? Until the answer nothing is sent. */
public class OnlineChoiceScreen extends Screen {
    private static final int INK = 0xFFFAFAFA, TEXT = 0xFFF4F6FC, MUTED = 0xFFE0E5F0;
    private static final int W = 320, H = 164, BUTTON_W = 142, BUTTON_H = 24;

    private final Screen parent;
    private int px, py;

    public OnlineChoiceScreen(Screen parent) {
        super(Component.literal("GhostVisuals online"));
        this.parent = parent;
    }

    /** Opens the question over the main menu when the player has not answered it yet. */
    public static void tick(Minecraft mc) {
        if (!GhostOnline.needsChoice() || WelcomeScreen.pending() || mc.level != null || mc.gui.overlay() != null) return;
        Screen now = mc.gui.screen();
        if (now instanceof GhostMenuScreen || now != null && now.getClass() == TitleScreen.class) {
            mc.gui.setScreen(new OnlineChoiceScreen(now));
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
        // Sample only the menu landscape. Keep the consent text legible over snow and bright skies.
        if (GlassBackdrop.ready()) {
            Glass.menu(ctx, px, py, W, H, 17f, Glass.tint(.65f), 1f, 18f, 15f);
        } else {
            RenderUtils.rounded(ctx, px, py, W, H, 17f, 0xDC101522);
        }
        RenderUtils.border(ctx, px, py, W, H, 17f, 0x54FFFFFF, .65f);
        text(ctx, MenuText.tr("Włączyć GhostVisuals online?", "Turn on GhostVisuals online?"), py + 20, INK, 15f);
        String[] lines = {
                MenuText.tr("Ty i inni gracze z tym modem zobaczycie duszka przy nickach,", "You and other players with this mod see a ghost by your nicks,"),
                MenuText.tr("a strona pokaże, ile osób teraz gra.", "and the website shows how many people play now."),
                MenuText.tr("Do ghostvisuals.xyz idzie losowy numer i zakodowane ID graczy,", "A random number and coded player IDs, yours and those nearby,"),
                MenuText.tr("Twoje i tych obok. Bez nicku i adresu serwera.", "go to ghostvisuals.xyz. No nick and no server address."),
        };
        for (int i = 0; i < lines.length; i++) {
            text(ctx, lines[i], py + 44 + i * 14 + (i > 1 ? 6 : 0), i > 1 ? MUTED : TEXT, 10.5f);
        }
        button(ctx, MenuText.tr("Nie, zostaw wyłączone", "No, keep it off"), left(), mouseX, mouseY);
        button(ctx, MenuText.tr("Włącz", "Turn on"), right(), mouseX, mouseY);
        text(ctx, MenuText.tr("Zmienisz to kiedy chcesz: menu moda, trzy kropki.", "Change it any time: mod menu, three dots."), py + H - 13, MUTED, 9f);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private int left() {
        return px + W / 2 - BUTTON_W - 5;
    }

    private int right() {
        return px + W / 2 + 5;
    }

    private int buttonY() {
        return py + H - 50;
    }

    private void text(GuiGraphicsExtractor ctx, String value, float cy, int color, float size) {
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, value, px + W / 2f, cy, color, size / 11f);
    }

    /** Both answers look the same on purpose. */
    private void button(GuiGraphicsExtractor ctx, String label, int x, int mx, int my) {
        boolean hover = in(mx, my, x);
        if (GlassBackdrop.ready()) {
            Glass.menu(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 11f, Glass.tint(.70f), 1f, 12f, 5f);
        }
        RenderUtils.rounded(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 11f, hover ? 0x36FFFFFF : 0x17FFFFFF);
        RenderUtils.border(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 11f, hover ? 0xBCFFFFFF : 0x60FFFFFF, .65f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + BUTTON_W / 2f, buttonY() + BUTTON_H / 2f, INK, 1f);
    }

    private boolean in(double mx, double my, int x) {
        return mx >= x && mx < x + BUTTON_W && my >= buttonY() && my < buttonY() + BUTTON_H;
    }

    private void answer(boolean yes) {
        GhostOnline.set(yes);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void onClose() {
        answer(false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() == 0 && (in(event.x(), event.y(), left()) || in(event.x(), event.y(), right()))) {
            answer(in(event.x(), event.y(), right()));
            return true;
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
