package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.Version;
import com.ghostvisuals.client.online.GhostOnline;
import com.ghostvisuals.client.update.Updater;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** A new version is out: what changed, and whether to download it. Without a yes nothing is downloaded. */
public class UpdateScreen extends Screen {
    private static final int INK = 0xFFFAFAFA, TEXT = 0xFFF4F6FC, MUTED = 0xFFC9CFDC;
    private static final int W = 340, BUTTON_W = 150, BUTTON_H = 24, LINE = 12, MOST_LINES = 14;
    private static final float SIZE = 10f;

    private static boolean asked;

    private final Screen parent;
    private final Updater.Release release;
    private final List<String> lines = new ArrayList<>();
    private int px, py, h;

    public UpdateScreen(Screen parent, Updater.Release release) {
        super(Component.literal("GhostVisuals " + release.version()));
        this.parent = parent;
        this.release = release;
    }

    /** Asks over the main menu, once per start, after the question about the online features. */
    public static void tick(Minecraft mc) {
        if (asked || mc.level != null || mc.gui.overlay() != null || GhostOnline.needsChoice()) return;
        Updater.check();
        Updater.Release release = Updater.found();
        if (release == null || !Updater.isOn()) return;
        Screen now = mc.gui.screen();
        if (now instanceof GhostMenuScreen || now != null && now.getClass() == TitleScreen.class) {
            asked = true;
            mc.gui.setScreen(new UpdateScreen(now, release));
        }
    }

    private void wrap(String text) {
        StringBuilder line = new StringBuilder("- ");
        for (String word : text.split(" ")) {
            if (line.length() > 2 && RenderUtils.stringWidth(Msdf.Face.MEDIUM, line + word) * SIZE / 11f > W - 44) {
                lines.add(line.toString());
                line = new StringBuilder("  ");
            }
            line.append(word).append(' ');
        }
        lines.add(line.toString().stripTrailing());
    }

    @Override
    protected void init() {
        // as many whole changes as fit in the window
        int room = Math.max(2, Math.min(MOST_LINES, (height - 132) / LINE));
        lines.clear();
        for (String change : release.lines()) {
            int before = lines.size();
            wrap(change.replace("**", "").replace("`", ""));
            boolean last = change.equals(release.lines().getLast());
            if (lines.size() > (last ? room : room - 1)) {
                lines.subList(before, lines.size()).clear();
                lines.add(Lang.t("The rest is on ghostvisuals.xyz"));
                break;
            }
        }
        h = 124 + lines.size() * LINE;
        px = (width - W) / 2;
        py = Math.max(2, (height - h) / 2);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        MenuBackground.draw(ctx, width, height, MenuOptions.background().getIndex());
        ctx.fill(0, 0, width, height, 0x42030812);
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        MenuDraw.floating(ctx, px, py, W, h, 17f, 1f);
        centered(ctx, Lang.f("GhostVisuals %s is out", release.version()), py + 21, INK, 15f);
        centered(ctx, Lang.f("You have %s. %s", Version.get(), release.heading()), py + 38, MUTED, SIZE);
        for (int i = 0; i < lines.size(); i++) {
            boolean more = lines.get(i).startsWith("  ");
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, lines.get(i).strip(), px + (more ? 26 : 20), py + 58 + i * LINE, TEXT, SIZE / 11f);
        }
        String under = switch (Updater.state()) {
            case IDLE -> Lang.f("%s MB from ghostvisuals.xyz. The old file is removed for you.", Math.max(1, Math.round(release.size() / 1048576f)));
            case DOWNLOADING -> Lang.f("Downloading... %s%%", Math.round(Updater.progress() * 100f));
            case READY -> Lang.t("Downloaded. The new version is there after you restart the game.");
            case FAILED -> Lang.t("The download did not work. You can try again.");
        };
        centered(ctx, under, py + h - 13, MUTED, 9f);
        if (Updater.state() == Updater.State.DOWNLOADING) {
            float x = px + 40, y = buttonY() + BUTTON_H / 2f - 3f, w = W - 80;
            RenderUtils.rounded(ctx, x, y, w, 6f, 3f, 0x38FFFFFF);
            RenderUtils.rounded(ctx, x, y, Math.max(6f, w * Updater.progress()), 6f, 3f, 0xFFFAFAFA);
        } else {
            boolean ready = Updater.state() == Updater.State.READY;
            button(ctx, Lang.t(ready ? "Keep playing" : "Later"), left(), mouseX, mouseY, false);
            button(ctx, Lang.t(ready ? "Close the game" : Updater.state() == Updater.State.FAILED ? "Try again" : "Update"), right(), mouseX, mouseY, true);
        }
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private int left() {
        return px + W / 2 - BUTTON_W - 5;
    }

    private int right() {
        return px + W / 2 + 5;
    }

    private int buttonY() {
        return py + h - 50;
    }

    private void centered(GuiGraphicsExtractor ctx, String value, float cy, int color, float size) {
        float w = RenderUtils.stringWidth(Msdf.Face.MEDIUM, value) * size / 11f;
        if (w > W - 24) size *= (W - 24) / w;
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, value, px + W / 2f, cy, color, size / 11f);
    }

    private void button(GuiGraphicsExtractor ctx, String label, int x, int mx, int my, boolean primary) {
        boolean hover = in(mx, my, x);
        if (Theme.background() == 0 && primary) {
            RenderUtils.rounded(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 9f, hover ? 0xFF55585F : 0xFF484A52);
        } else if (Theme.background() == 0) {
            Glass.solidCard(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 9f, hover ? 1f : 0f, 0f, 1f);
        } else {
            RenderUtils.rounded(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 11f, primary ? hover ? 0x66FFFFFF : 0x48FFFFFF : hover ? 0x36FFFFFF : 0x17FFFFFF);
            RenderUtils.border(ctx, x, buttonY(), BUTTON_W, BUTTON_H, 11f, hover ? 0xBCFFFFFF : 0x60FFFFFF, .65f);
        }
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + BUTTON_W / 2f, buttonY() + BUTTON_H / 2f, INK, 1f);
    }

    private boolean in(double mx, double my, int x) {
        return MenuDraw.inside(mx, my, x, buttonY(), BUTTON_W, BUTTON_H);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() == 0 && Updater.state() != Updater.State.DOWNLOADING) {
            if (in(event.x(), event.y(), left())) {
                MenuDraw.click();
                onClose();
                return true;
            }
            if (in(event.x(), event.y(), right())) {
                MenuDraw.click();
                if (Updater.state() == Updater.State.READY) Minecraft.getInstance().stop();
                else Updater.download();
                return true;
            }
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
