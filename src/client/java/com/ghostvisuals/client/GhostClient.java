package com.ghostvisuals.client;

import com.ghostvisuals.GhostMod;
import com.ghostvisuals.client.gui.ClickGuiScreen;
import com.ghostvisuals.client.module.ModuleManager;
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

public class GhostClient implements ClientModInitializer {
    private static KeyMapping openGui;
    private static KeyMapping emoteKey;
    private static KeyMapping hudKey;

    public static String hudKeyLabel() {
        return hudKey.getTranslatedKeyMessage().getString();
    }

    public static boolean matchesHudKey(net.minecraft.client.input.KeyEvent event) {
        return hudKey.matches(event);
    }

    public static void bindHudKey(net.minecraft.client.input.KeyEvent event) {
        hudKey.setKey(InputConstants.getKey(event));
        KeyMapping.resetMapping();
        net.minecraft.client.Minecraft.getInstance().options.save();
    }

    public static String emoteKeyLabel() {
        return emoteKey.isUnbound() ? Lang.t("None") : emoteKey.getTranslatedKeyMessage().getString();
    }

    public static boolean matchesEmoteKey(net.minecraft.client.input.KeyEvent event) {
        return emoteKey.matches(event);
    }

    /** Asks the keyboard or the mouse itself, because an open screen takes the keys away from the game. */
    public static boolean emoteKeyDown() {
        return held(emoteKey);
    }

    public static boolean held(KeyMapping mapping) {
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
        long window = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
        if (key.getType() == InputConstants.Type.MOUSE) return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() > 0 && GLFW.glfwGetKey(window, key.getValue()) == GLFW.GLFW_PRESS;
    }

    public static boolean emoteKeySet() {
        return !emoteKey.isUnbound();
    }

    /** Escape leaves the emote wheel without a key. */
    public static void bindEmoteKey(net.minecraft.client.input.KeyEvent event) {
        emoteKey.setKey(event.key() == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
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

    @Override
    public void onInitializeClient() {
        openGui = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ghostvisuals.open_gui",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_INSERT,
                new KeyMapping.Category(Identifier.fromNamespaceAndPath("ghostvisuals", "category"))
        ));

        emoteKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ghostvisuals.emotes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, openGui.getCategory()));
        hudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ghostvisuals.hud_editor", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, openGui.getCategory()));

        ModuleManager.getInstance();
        com.ghostvisuals.client.config.ConfigManager.init();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(c -> com.ghostvisuals.client.config.ConfigManager.onShutdown());

        com.ghostvisuals.client.knife.Knife.init();
        registerChatControls();
        com.ghostvisuals.client.discord.DiscordPresence.start();
        com.ghostvisuals.client.online.GhostOnline.start();
        com.ghostvisuals.client.command.GhostCommands.register();
        com.ghostvisuals.client.cosmetics.Kite.register();
        com.ghostvisuals.client.cosmetics.Balloons.register();
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) com.ghostvisuals.client.hud.Combat.chat(message.getString());
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                com.ghostvisuals.client.module.SafeMode.joined(client.getCurrentServer() == null ? null : client.getCurrentServer().ip));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            com.ghostvisuals.client.gui.WindowBrand.tick(client.getWindow().handle());
            if (openGui.consumeClick()) {
                Screen current = client.gui.screen();
                if (current instanceof ClickGuiScreen) {
                    current.onClose();
                } else if (current == null) {
                    client.gui.setScreen(new ClickGuiScreen());
                }
            }

            if (emoteKey.consumeClick() && client.player != null && client.gui.screen() == null) {
                client.gui.setScreen(new com.ghostvisuals.client.emote.EmoteWheelScreen());
                while (emoteKey.consumeClick()) { }
            }
            if (hudKey.consumeClick()) {
                while (hudKey.consumeClick()) { }
                if (client.player != null && client.gui.screen() == null && com.ghostvisuals.client.hud.HudManager.get() != null) {
                    client.gui.setScreen(new com.ghostvisuals.client.gui.HudEditorScreen(null));
                }
            }
            com.ghostvisuals.client.emote.Emotes.tick(client);
            com.ghostvisuals.client.cosmetics.Kite.tick(client);
            com.ghostvisuals.client.cosmetics.Balloons.tick(client);
            com.ghostvisuals.client.module.modules.visuals.WaterColor.tick(client);

            com.ghostvisuals.client.module.ModuleKeys.tick(client);

            com.ghostvisuals.client.gui.GhostMenuScreen.tick(client);
            com.ghostvisuals.client.gui.WelcomeScreen.tick(client);
            com.ghostvisuals.client.gui.OnlineChoiceScreen.tick(client);
            com.ghostvisuals.client.gui.UpdateScreen.tick(client);
            com.ghostvisuals.client.command.GhostCommands.tick(client);
            com.ghostvisuals.client.config.ConfigManager.tick();
            com.ghostvisuals.client.discord.DiscordPresence.tick(client);
            ModuleManager.getInstance().onTick();
        });

        com.ghostvisuals.client.gui.GhostMenuScreen.registerReturnButton();
        GhostMod.LOGGER.info("Ghost client initialized");
    }

    /** The open chat keeps the HUD as in game; only the media buttons (and the hand gizmo) take clicks. */
    private static void registerChatControls() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof ChatScreen)) return;

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (com.ghostvisuals.client.hud.ViewModelGizmo.click(event.x(), event.y(), event.button(), scaledWidth, scaledHeight)) return false;
                if (event.button() != 0 || !com.ghostvisuals.client.module.modules.visuals.Hud.isActive()) return true;
                return !com.ghostvisuals.client.hud.HudManager.get().mediaClick((float) event.x(), (float) event.y());
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) ->
                    !com.ghostvisuals.client.hud.ViewModelGizmo.release());
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, hAmount, vAmount) ->
                    !com.ghostvisuals.client.hud.ViewModelGizmo.scroll(mx, my, vAmount, scaledWidth, scaledHeight));

            ScreenEvents.afterExtract(screen).register((s, graphics, mx, my, tickDelta) -> {
                if (!com.ghostvisuals.client.hud.ViewModelGizmo.visible()) return;
                if (com.ghostvisuals.client.hud.ViewModelGizmo.dragging()) {
                    boolean down = GLFW.glfwGetMouseButton(client.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
                    if (down) com.ghostvisuals.client.hud.ViewModelGizmo.drag(mx, my);
                    else com.ghostvisuals.client.hud.ViewModelGizmo.release();
                }
                com.ghostvisuals.client.hud.ViewModelGizmo.render(graphics, scaledWidth, scaledHeight, mx, my);
            });
        });
    }
}
