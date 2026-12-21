package com.astravisuals.client;

import com.astravisuals.AstraMod;
import com.astravisuals.client.gui.ClickGuiScreen;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

public class AstraClient implements ClientModInitializer {
    private static KeyMapping openGui;

    public static String guiKeyLabel() {
        return openGui.getTranslatedKeyMessage().getString();
    }

    public static boolean matchesGuiKey(net.minecraft.client.input.KeyEvent event) {
        return openGui.matches(event);
    }

    public static void bindGuiKey(net.minecraft.client.input.KeyEvent event) {
        openGui.setKey(InputConstants.getKey(event));
        KeyMapping.resetMapping();
        net.minecraft.client.Minecraft.getInstance().options.save();
    }
    private static final Set<Integer> pressedKeys = new HashSet<>();

    @Override
    public void onInitializeClient() {
        openGui = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.astravisuals.open_gui",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_INSERT,
                new KeyMapping.Category(Identifier.fromNamespaceAndPath("astravisuals", "category"))
        ));

        ModuleManager.getInstance();
        com.astravisuals.client.config.ConfigManager.init();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(c -> com.astravisuals.client.config.ConfigManager.onShutdown());

        registerChatEditing();
        com.astravisuals.client.discord.DiscordPresence.start();


        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openGui.consumeClick()) {
                Screen current = client.gui.screen();
                if (current instanceof ClickGuiScreen) {
                    current.onClose();
                } else if (current == null) {
                    client.setScreenAndShow(new ClickGuiScreen());
                }
            }

            if (client.gui.screen() == null && client.player != null && client.getWindow() != null) {
                com.mojang.blaze3d.platform.Window window = client.getWindow();
                for (Module module : ModuleManager.getInstance().getModules()) {
                    int key = module.getKey();
                    if (key != GLFW.GLFW_KEY_UNKNOWN) {
                        boolean isDown = InputConstants.isKeyDown(window, key);
                        boolean wasDown = pressedKeys.contains(key);
                        boolean hold = module.getBindMode() == Module.BindMode.HOLD;
                        if (isDown && !wasDown) {
                            if (hold) module.setEnabled(true);
                            else module.toggle();
                            pressedKeys.add(key);
                        } else if (!isDown && wasDown) {
                            if (hold) module.setEnabled(false);
                            pressedKeys.remove(key);
                        }
                    }
                }
            }

            com.astravisuals.client.config.ConfigManager.tick();
            com.astravisuals.client.discord.DiscordPresence.tick(client);
            com.astravisuals.client.hud.StatsSampler.tick(client);
            ModuleManager.getInstance().onTick();
        });

        AstraMod.LOGGER.info("Ghost client initialized");
    }

    private static long chatNanos;

    /** While the chat is open the HUD can be dragged, scaled and configured without opening the editor. */
    private static void registerChatEditing() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof ChatScreen)) return;
            var editing = com.astravisuals.client.hud.HudEditing.chat();
            chatNanos = 0L;

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (com.astravisuals.client.hud.ViewModelGizmo.click(event.x(), event.y(), event.button(), scaledWidth, scaledHeight)) return false;
                if (!com.astravisuals.client.module.modules.visuals.Hud.isActive()) return true;
                return !editing.click(event.x(), event.y(), event.button(), scaledWidth, scaledHeight);
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) ->
                    !(com.astravisuals.client.hud.ViewModelGizmo.release() ||com.astravisuals.client.module.modules.visuals.Hud.isActive() && editing.release(scaledWidth, scaledHeight)));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, hAmount, vAmount) ->
                    !(com.astravisuals.client.hud.ViewModelGizmo.scroll(mx, my, vAmount, scaledWidth, scaledHeight) ||com.astravisuals.client.module.modules.visuals.Hud.isActive()
                            && editing.scroll(mx, my, vAmount, scaledWidth, scaledHeight)));

            ScreenEvents.afterExtract(screen).register((s, graphics, mx, my, tickDelta) -> {
                if (com.astravisuals.client.hud.ViewModelGizmo.visible()) {
                    if (com.astravisuals.client.hud.ViewModelGizmo.dragging()) {
                        boolean down = GLFW.glfwGetMouseButton(client.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
                        if (down) com.astravisuals.client.hud.ViewModelGizmo.drag(mx, my);
                        else com.astravisuals.client.hud.ViewModelGizmo.release();
                    }
                    com.astravisuals.client.hud.ViewModelGizmo.render(graphics, scaledWidth, scaledHeight, mx, my);
                }
                if (!com.astravisuals.client.module.modules.visuals.Hud.isActive()) return;
                long now = System.nanoTime();
                float dt = chatNanos == 0L ? 1f / 60f : Math.min(0.1f, (now - chatNanos) / 1_000_000_000f);
                chatNanos = now;

                if (editing.active()) {
                    boolean down = GLFW.glfwGetMouseButton(client.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
                    if (down) editing.dragTo(mx, my, scaledWidth, scaledHeight);
                    else editing.release(scaledWidth, scaledHeight);
                }
                editing.renderOverlay(graphics, scaledWidth, scaledHeight, mx, my, dt, 1f);
            });
            ScreenEvents.remove(screen).register(s -> editing.cancel());
        });
    }
}
