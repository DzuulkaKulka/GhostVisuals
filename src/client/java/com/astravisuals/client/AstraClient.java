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
    private static KeyMapping emoteKey;

    public static String emoteKeyLabel() {
        return emoteKey.getTranslatedKeyMessage().getString();
    }

    public static boolean matchesEmoteKey(net.minecraft.client.input.KeyEvent event) {
        return emoteKey.matches(event);
    }

    public static void bindEmoteKey(net.minecraft.client.input.KeyEvent event) {
        emoteKey.setKey(InputConstants.getKey(event));
        KeyMapping.resetMapping();
        net.minecraft.client.Minecraft.getInstance().options.save();
    }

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

        emoteKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.astravisuals.emotes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, openGui.getCategory()));

        ModuleManager.getInstance();
        com.astravisuals.client.config.ConfigManager.init();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(c -> com.astravisuals.client.config.ConfigManager.onShutdown());

        com.astravisuals.client.knife.Knife.init();
        registerChatControls();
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

            if (emoteKey.consumeClick() && client.player != null && client.gui.screen() == null) {
                client.setScreenAndShow(new com.astravisuals.client.emote.EmoteWheelScreen());
            }
            com.astravisuals.client.emote.Emotes.tick(client);

            boolean focused = client.getWindow() != null
                    && GLFW.glfwGetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_FOCUSED) == 1;
            if (!focused) {
                // Alt-tab / lost focus: release hold modules and forget keys, so nothing fires on return.
                // Keys act the moment they go down, so an Alt that turned out to be Alt+Tab is undone here.
                for (Module module : ModuleManager.getInstance().getModules()) {
                    int key = module.getKey();
                    if (!pressedKeys.contains(key)) continue;
                    if (module.getBindMode() == Module.BindMode.HOLD) module.setEnabled(false);
                    else if (key == GLFW.GLFW_KEY_LEFT_ALT || key == GLFW.GLFW_KEY_RIGHT_ALT) module.toggle();
                }
                pressedKeys.clear();
            } else if (client.gui.screen() == null && client.player != null && client.getWindow() != null) {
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

            com.astravisuals.client.gui.GhostMenuScreen.tick(client);
            com.astravisuals.client.config.ConfigManager.tick();
            com.astravisuals.client.discord.DiscordPresence.tick(client);
            ModuleManager.getInstance().onTick();
        });

        com.astravisuals.client.gui.GhostMenuScreen.registerReturnButton();
        AstraMod.LOGGER.info("Ghost client initialized");
    }

    /** The open chat keeps the HUD as in game; only the media buttons (and the hand gizmo) take clicks. */
    private static void registerChatControls() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof ChatScreen)) return;

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (com.astravisuals.client.hud.ViewModelGizmo.click(event.x(), event.y(), event.button(), scaledWidth, scaledHeight)) return false;
                if (event.button() != 0 || !com.astravisuals.client.module.modules.visuals.Hud.isActive()) return true;
                return !com.astravisuals.client.hud.HudManager.get().mediaClick((float) event.x(), (float) event.y());
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) ->
                    !com.astravisuals.client.hud.ViewModelGizmo.release());
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, hAmount, vAmount) ->
                    !com.astravisuals.client.hud.ViewModelGizmo.scroll(mx, my, vAmount, scaledWidth, scaledHeight));

            ScreenEvents.afterExtract(screen).register((s, graphics, mx, my, tickDelta) -> {
                if (!com.astravisuals.client.hud.ViewModelGizmo.visible()) return;
                if (com.astravisuals.client.hud.ViewModelGizmo.dragging()) {
                    boolean down = GLFW.glfwGetMouseButton(client.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
                    if (down) com.astravisuals.client.hud.ViewModelGizmo.drag(mx, my);
                    else com.astravisuals.client.hud.ViewModelGizmo.release();
                }
                com.astravisuals.client.hud.ViewModelGizmo.render(graphics, scaledWidth, scaledHeight, mx, my);
            });
        });
    }
}
