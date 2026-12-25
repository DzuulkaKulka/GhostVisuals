package com.astravisuals.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that gets clicks and keys as events, the way the newest game passes them. */
public abstract class EventScreen extends Screen {
    private long clickedAt;
    private int clickedWith = -1;

    protected EventScreen(Component title) {
        super(title);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    public boolean keyReleased(KeyEvent event) {
        return super.keyReleased(event.key(), event.scancode(), event.modifiers());
    }

    public boolean charTyped(CharacterEvent event) {
        return super.charTyped((char) event.codepoint(), event.modifiers());
    }

    /** Only the buttons: OwnBackgroundMixin draws the background before the screen begins. */
    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        for (var button : renderables) button.render(ctx, mouseX, mouseY, delta);
    }

    protected void renderBlurredBackground(GuiGraphics ctx) {
        ctx.flush();
        super.renderBlurredBackground();
    }

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        long now = System.currentTimeMillis();
        boolean twice = button == clickedWith && now - clickedAt < 250;
        clickedAt = now;
        clickedWith = button;
        return mouseClicked(new MouseButtonEvent(x, y, button), twice);
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(new MouseButtonEvent(x, y, button));
    }

    @Override
    public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return mouseDragged(new MouseButtonEvent(x, y, button), dx, dy);
    }

    @Override
    public final boolean keyPressed(int key, int scancode, int modifiers) {
        return keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    @Override
    public final boolean keyReleased(int key, int scancode, int modifiers) {
        return keyReleased(new KeyEvent(key, scancode, modifiers));
    }

    @Override
    public final boolean charTyped(char typed, int modifiers) {
        return charTyped(new CharacterEvent(typed, modifiers));
    }
}
