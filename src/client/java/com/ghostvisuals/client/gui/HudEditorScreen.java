package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.hud.HudEditing;
import com.ghostvisuals.client.hud.HudManager;
import com.ghostvisuals.client.hud.HudStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/**
 * Full-screen HUD layout editor: the interaction lives in {@link HudEditing}
 * (shared with the chat), this screen adds the bottom bar (reset, done).
 */
public class HudEditorScreen extends Screen {

    private static final int INK = 0xFFE6E8EB;
    private static final int MUTED = 0xFF8B9099;

    private final Screen parent;
    private final HudManager hud = HudManager.get();
    private final HudEditing editing = new HudEditing();

    private final Animation openA = new Animation(0f);
    private final Map<String, Animation> anims = new HashMap<>();
    private long lastNanos;

    public HudEditorScreen(Screen parent) {
        super(Component.literal(Lang.t("HUD layout")));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void onClose() {
        if (com.ghostvisuals.client.config.ConfigManager.isAutoSave()) com.ghostvisuals.client.config.ConfigManager.save();
        if (parent != null) Minecraft.getInstance().gui.setScreen(parent);
        else super.onClose();
    }

    private float dt() {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1f / 60f : (now - lastNanos) / 1_000_000_000f;
        lastNanos = now;
        return Math.max(0f, Math.min(0.1f, dt));
    }

    private float anim(String id, boolean on, float dt) {
        return anims.computeIfAbsent(id, k -> new Animation(0f)).update(on ? 1f : 0f, dt, 22f);
    }

    // ═════════════════════════════════════════════════════════════════
    // Render
    // ═════════════════════════════════════════════════════════════════

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        float dt = dt();
        float open = openA.update(1f, dt, 18f);
        ctx.fill(0, 0, width, height, Theme.mulAlpha(0x38000000, open));

        hud.render(ctx, width, height, dt, true, editing.drag);
        drawBar(ctx, mouseX, mouseY, dt, open);
        editing.renderOverlay(ctx, width, height, mouseX, mouseY, dt, open);
        if (!editing.menuOpen()) com.ghostvisuals.client.hud.ViewModelGizmo.render(ctx, width, height, mouseX, mouseY);
    }

    private float[] doneRect() {
        return new float[]{width - 14f - 52f, height - 14f - 18f, 52f, 18f};
    }

    /** When "Reset all" was clicked the first time; it takes a second click, because nothing brings the settings back. */
    private long asked;

    private boolean sure() {
        return asked != 0L && System.nanoTime() - asked < 4_000_000_000L;
    }

    private float[] resetRect() {
        return new float[]{width - 14f - 52f - 6f - 70f, height - 14f - 18f, 70f, 18f};
    }

    private void drawBar(GuiGraphicsExtractor ctx, int mx, int my, float dt, float open) {
        String hint = Lang.t("Right click to edit or add   /   Drag to move   /   Scroll to resize");
        float hw = HudStyle.width(Msdf.Face.REGULAR, hint, 7.5f);
        float hintSize = 7.5f * Math.min(1f, Math.max(1f, width - 28f) / Math.max(hw, 1f));
        hw = HudStyle.width(Msdf.Face.REGULAR, hint, hintSize);
        float hx = (width - hw) / 2f;
        float hy = height - 46f;
        HudStyle.surface(ctx, hx-10, hy-8, hw+20, 16, 6, HudStyle.PANEL, open);
        HudStyle.text(ctx, Msdf.Face.REGULAR, hint, hx, hy, Theme.mulAlpha(MUTED, open), hintSize);

        button(ctx, resetRect(), Lang.t(sure() ? "Are you sure?" : "Reset all"), false, mx, my, dt, open);
        button(ctx, doneRect(), Lang.t("Done"), true, mx, my, dt, open);
    }

    private void button(GuiGraphicsExtractor ctx, float[] r, String label, boolean primary, int mx, int my, float dt, float open) {
        float v = anim("b" + label, in(mx, my, r), dt);
        float lw = HudStyle.width(Msdf.Face.MEDIUM, label, 7.5f);
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, r[0], r[1], r[2], r[3], 7f, v, primary ? 1f : 0f, open);
        } else {
            HudStyle.surface(ctx, r[0], r[1], r[2], r[3], 7f, HudStyle.PANEL, open);
            RenderUtils.rounded(ctx, r[0], r[1], r[2], r[3], 7f,
                    Theme.withAlpha(Theme.accent(), ((primary ? .15f : 0f) + .13f*v)*open));
        }
        HudStyle.text(ctx, Msdf.Face.MEDIUM, label, r[0]+(r[2]-lw)/2f, r[1]+r[3]/2f,
                Theme.mulAlpha(INK,open),7.5f);
    }

    // ═════════════════════════════════════════════════════════════════
    // Input
    // ═════════════════════════════════════════════════════════════════

    private static boolean in(double mx, double my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mx = event.x(), my = event.y();
        int button = event.button();

        if (editing.menuOpen()) return editing.click(mx, my, button, width, height);
        if (com.ghostvisuals.client.hud.ViewModelGizmo.click(mx, my, button, width, height)) return true;


        if (button == 0) {
            if (in(mx, my, doneRect())) {
                onClose();
                return true;
            }
            if (in(mx, my, resetRect())) {
                if (sure()) {
                    hud.resetAll();
                    asked = 0L;
                } else asked = System.nanoTime();
                return true;
            }
            if (hud.island().click((float) mx, (float) my)) return true;
        }

        if (editing.click(mx, my, button, width, height)) return true;
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (com.ghostvisuals.client.hud.ViewModelGizmo.drag(event.x(), event.y())) return true;
        if (editing.dragTo(event.x(), event.y(), width, height)) return true;
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (com.ghostvisuals.client.hud.ViewModelGizmo.release()) return true;
        if (editing.release(width, height)) return true;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double vAmount) {
        if (com.ghostvisuals.client.hud.ViewModelGizmo.scroll(mouseX, mouseY, vAmount, width, height)) return true;
        if (editing.scroll(mouseX, mouseY, vAmount, width, height)) return true;
        return super.mouseScrolled(mouseX, mouseY, hAmount, vAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (editing.menuOpen()) {
                editing.closeMenu();
                return true;
            }
            onClose();
            return true;
        }
        // the key that opened the editor closes it again
        if (com.ghostvisuals.client.GhostClient.matchesHudKey(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
