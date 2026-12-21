package com.astravisuals.client.gui;

import com.astravisuals.AstraMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The buttons that other mods put on the game's server list, offered on the Ghost one: the In-Game Account
 * Switcher, vProxyManager and ViaFabricPlus. Each appears only when its mod is installed.
 */
final class ModScreens {

    private ModScreens() {}

    private static Supplier<PlayerSkin> skin;
    private static Object skinOwner;

    static List<GhostGridScreen.Chip> chips(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        List<GhostGridScreen.Chip> chips = new ArrayList<>();
        if (has("ias")) {
            String name = mc.getUser().getName();
            chips.add(new GhostGridScreen.Chip(name, (ctx, x, y, size, alpha) -> {
                Object owner = mc.getGameProfile();
                if (owner != skinOwner) {
                    skinOwner = owner;
                    skin = mc.getSkinManager().createLookup(mc.getGameProfile(), false);
                }
                FaceSdf.draw(ctx, skin.get(), x, y, size, 4f, Theme.withAlpha(0xFFFFFF, alpha));
            }, () -> open(() -> (Screen) Class.forName("ru.vidtu.ias.screen.AccountScreen")
                    .getConstructor(Screen.class).newInstance(parent))));
        }
        if (has("vproxymanager")) {
            chips.add(new GhostGridScreen.Chip("Proxy", icon("vproxymanager"), () -> open(() -> (Screen) Class
                    .forName("de.vortexnetwork.vproxymanager.ui.ProxyManagerScreen")
                    .getConstructor(Screen.class).newInstance(parent))));
        }
        if (has("viafabricplus")) {
            chips.add(new GhostGridScreen.Chip(version(), icon("viafabricplus"), () -> {
                try {
                    Object screens = call("screens");
                    Class.forName("com.viaversion.viafabricplus.api.screen.Screens")
                            .getMethod("openViaFabricPlusScreen", Screen.class).invoke(screens, parent);
                } catch (Throwable e) {
                    AstraMod.LOGGER.warn("Could not open the ViaFabricPlus screen", e);
                }
            }));
        }
        return chips;
    }

    /** ViaFabricPlus keeps its own setting for servers joined by address; its button on the game's list does this. */
    static void markDirect(ServerData data) {
        if (!has("viafabricplus")) return;
        try {
            data.getClass().getMethod("viaFabricPlus$passDirectConnectScreen", boolean.class).invoke(data, true);
        } catch (Throwable e) {
            AstraMod.LOGGER.warn("ViaFabricPlus was not told about the direct connection", e);
        }
    }

    private static boolean has(String mod) {
        return FabricLoader.getInstance().isModLoaded(mod);
    }

    private static GhostGridScreen.Picture icon(String mod) {
        Identifier id = Identifier.fromNamespaceAndPath(mod, "icon.png");
        return (ctx, x, y, size, alpha) -> ImgSdf.draw(ctx, id, x, y, size, size, 3f,
                Theme.withAlpha(0xFFFFFF, alpha));
    }

    /** Calls a method of ViaFabricPlus's public API. */
    private static Object call(String method) throws ReflectiveOperationException {
        Object api = Class.forName("com.viaversion.viafabricplus.ViaFabricPlus").getMethod("api").invoke(null);
        return Class.forName("com.viaversion.viafabricplus.api.ViaFabricPlusAPI").getMethod(method).invoke(api);
    }

    /** The version ViaFabricPlus will talk to servers in. */
    private static String version() {
        try {
            Object version = call("targetVersion");
            return String.valueOf(version.getClass().getMethod("getName").invoke(version));
        } catch (Throwable ignored) {
            return "ViaFabricPlus";
        }
    }

    private static void open(Factory factory) {
        try {
            Minecraft.getInstance().setScreenAndShow(factory.create());
        } catch (Throwable e) {
            AstraMod.LOGGER.warn("Could not open the mod's screen", e);
        }
    }

    private interface Factory {
        Screen create() throws Exception;
    }
}
