package com.astravisuals.client.gui;

import com.astravisuals.AstraMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.LanServer;
import net.minecraft.client.server.LanServerDetection;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Multiplayer: every saved (and LAN) server is a tile. */
public class GhostServersScreen extends GhostGridScreen {

    /** Name lookups can block for seconds, so they never run on the game thread. */
    private static final ExecutorService PINGS = Executors.newFixedThreadPool(4, task -> {
        Thread thread = new Thread(task, "Ghost server ping");
        thread.setDaemon(true);
        return thread;
    });

    private record Icon(byte[] bytes, FaviconTexture texture) {}

    private ServerList servers;
    private ServerStatusPinger pinger;
    private LanServerDetection.LanServerList lanList;
    private LanServerDetection.LanServerDetector lanDetector;
    private final List<LanServer> lan = new ArrayList<>();
    private final Map<ServerData, Icon> icons = new HashMap<>();

    public GhostServersScreen(Screen parent) {
        super(parent, "Multiplayer");
    }

    @Override
    protected void init() {
        super.init();
        if (servers == null) start();
    }

    private void start() {
        Minecraft mc = Minecraft.getInstance();
        servers = new ServerList(mc);
        servers.load();
        pinger = new ServerStatusPinger();
        lan.clear();
        try {
            lanList = new LanServerDetection.LanServerList();
            lanDetector = new LanServerDetection.LanServerDetector(lanList);
            lanDetector.start();
        } catch (Exception e) {
            AstraMod.LOGGER.warn("LAN server search is not available", e);
        }
        for (int i = 0; i < servers.size(); i++) ping(servers.get(i), servers, pinger);
    }

    private void stop() {
        if (lanDetector != null) lanDetector.interrupt();
        lanDetector = null;
        lanList = null;
        if (pinger != null) pinger.removeAll();
        pinger = null;
        icons.values().forEach(icon -> icon.texture().close());
        icons.clear();
        servers = null;
    }

    private void ping(ServerData data, ServerList list, ServerStatusPinger with) {
        Minecraft mc = Minecraft.getInstance();
        data.setState(ServerData.State.PINGING);
        data.ping = -1;
        data.motd = CommonComponents.EMPTY;
        EventLoopGroupHolder group = EventLoopGroupHolder.remote(mc.options.useNativeTransport());
        PINGS.submit(() -> {
            try {
                with.pingServer(data, () -> mc.execute(list::save), () -> data.setState(
                        data.protocol == SharedConstants.getCurrentVersion().protocolVersion()
                                ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE), group);
            } catch (Exception e) {
                data.setState(ServerData.State.UNREACHABLE);
            }
        });
    }

    @Override
    public void tick() {
        super.tick();
        if (pinger != null) pinger.tick();
        if (lanList != null) {
            List<LanServer> found = lanList.takeDirtyServers();
            if (found != null) {
                lan.clear();
                lan.addAll(found);
            }
        }
    }

    @Override
    public void removed() {
        stop();
        super.removed();
    }

    @Override
    protected String heading() {
        return tr("Wielu graczy", "Multiplayer");
    }

    @Override
    protected String summary() {
        if (servers != null && servers.size() == 0 && lan.isEmpty()) {
            return tr("Dodaj pierwszy serwer kafelkiem z plusem", "Add your first server with the plus tile");
        }
        return tr("Kliknij, żeby dołączyć. Prawy przycisk: więcej", "Click to join. Right click for more");
    }

    private Identifier icon(ServerData data) {
        byte[] bytes = data.getIconBytes();
        Icon old = icons.get(data);
        if (bytes == null) return old == null ? null : old.texture().textureLocation();
        if (old != null && Arrays.equals(old.bytes(), bytes)) return old.texture().textureLocation();
        if (old != null) old.texture().close();
        icons.remove(data);
        FaviconTexture texture = null;
        try {
            NativeImage image = NativeImage.read(bytes);
            texture = FaviconTexture.forServer(Minecraft.getInstance().getTextureManager(), data.ip);
            texture.upload(image);
            icons.put(data, new Icon(bytes, texture));
            return texture.textureLocation();
        } catch (Exception e) {
            if (texture != null) texture.close();
            data.setIconBytes(null);
            return null;
        }
    }

    private static boolean unreachable(ServerData data) {
        return data.state() == ServerData.State.UNREACHABLE
                || data.motd != null && data.motd.getContents() instanceof TranslatableContents text
                && text.getKey().startsWith("multiplayer.status.cannot");
    }

    private void join(Screen from, ServerData data) {
        ConnectScreen.startConnecting(from, Minecraft.getInstance(), ServerAddress.parseString(data.ip), data,
                false, null);
    }

    @Override
    protected List<Tile> tiles() {
        List<Tile> tiles = new ArrayList<>();
        tiles.add(new Tile("+", tr("Dodaj serwer", "Add server"), "", null, -1, 0, this::add, List.of()));
        if (servers == null) return tiles;
        for (int i = 0; i < servers.size(); i++) {
            ServerData data = servers.get(i);
            String sub;
            int dot;
            if (unreachable(data)) {
                sub = tr("Niedostępny", "Offline");
                dot = 0xFF6464;
            } else if (data.state() == ServerData.State.SUCCESSFUL || data.state() == ServerData.State.INCOMPATIBLE) {
                int online = data.players == null ? -1 : data.players.online();
                String players = online < 0 ? "" : online < 1000 ? online + (polish ? " os." : " on") : (online + 500) / 1000 + (polish ? " tys." : "k");
                String delay = data.ping >= 0 ? data.ping + " ms" : "";
                sub = players.isEmpty() || delay.isEmpty() ? players + delay : players + " · " + delay;
                dot = data.state() == ServerData.State.INCOMPATIBLE ? 0xFFB347
                        : data.ping > 180 ? 0xFFD966 : 0x6BE38A;
            } else {
                sub = tr("Sprawdzam…", "Pinging…");
                dot = 0x9A9DAA;
            }
            Runnable play = () -> join(this, data);
            tiles.add(new Tile(i + " " + data.ip, data.name, sub, icon(data), 0, dot, play, actions(
                    new Action(tr("Dołącz", "Join"), false, play),
                    new Action(tr("Edytuj", "Edit"), false, () -> edit(data)),
                    new Action(tr("Usuń", "Delete"), true, () -> delete(data)))));
        }
        for (LanServer server : lan) {
            ServerData data = new ServerData(server.getMotd(), server.getAddress(), ServerData.Type.LAN);
            tiles.add(new Tile("lan " + server.getAddress(), server.getMotd(), "LAN", null, Msdf.GLOBE, 0x6BE38A,
                    () -> join(this, data), List.of()));
        }
        return tiles;
    }

    private void add() {
        Minecraft mc = Minecraft.getInstance();
        ServerList list = servers;
        ServerData data = new ServerData("", "", ServerData.Type.OTHER);
        mc.setScreenAndShow(new ManageServerScreen(this, Component.translatable("manageServer.add.title"), yes -> {
            if (yes) {
                ServerData hidden = list.unhide(data.ip);
                if (hidden != null) hidden.copyNameIconFrom(data);
                else list.add(data, false);
                list.save();
            }
            mc.setScreenAndShow(this);
        }, data));
    }

    private void edit(ServerData data) {
        Minecraft mc = Minecraft.getInstance();
        ServerList list = servers;
        ServerData copy = new ServerData(data.name, data.ip, ServerData.Type.OTHER);
        copy.copyFrom(data);
        mc.setScreenAndShow(new ManageServerScreen(this, Component.translatable("manageServer.edit.title"), yes -> {
            if (yes) {
                data.name = copy.name;
                data.ip = copy.ip;
                data.copyFrom(copy);
                list.save();
            }
            mc.setScreenAndShow(this);
        }, copy));
    }

    private void delete(ServerData data) {
        Minecraft mc = Minecraft.getInstance();
        ServerList list = servers;
        mc.setScreenAndShow(new ConfirmScreen(yes -> {
            if (yes) {
                list.remove(data);
                list.save();
            }
            mc.setScreenAndShow(this);
        }, Component.translatable("selectServer.deleteQuestion"),
                Component.translatable("selectServer.deleteWarning", data.name),
                Component.translatable("selectServer.deleteButton"), CommonComponents.GUI_CANCEL));
    }

    private void direct() {
        Minecraft mc = Minecraft.getInstance();
        ServerData data = new ServerData(Component.translatable("selectServer.defaultName").getString(), "",
                ServerData.Type.OTHER);
        mc.setScreenAndShow(new DirectJoinServerScreen(this, yes -> {
            if (yes) {
                ModScreens.markDirect(data);
                join(this, data);
            }
            else mc.setScreenAndShow(this);
        }, data));
    }

    @Override
    protected List<Chip> chips() {
        return ModScreens.chips(this);
    }

    @Override
    protected List<Button> buttons() {
        Minecraft mc = Minecraft.getInstance();
        return List.of(
                new Button(tr("Połącz po adresie", "Direct connect"), this::direct),
                new Button(tr("Odśwież", "Refresh"), () -> {
                    stop();
                    start();
                }),
                // an anonymous subclass is not swapped back to this page
                new Button(tr("Klasyczna lista", "Classic list"),
                        () -> mc.setScreenAndShow(new JoinMultiplayerScreen(this) {})));
    }
}
