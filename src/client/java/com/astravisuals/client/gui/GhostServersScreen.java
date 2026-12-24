package com.astravisuals.client.gui;

import com.astravisuals.AstraMod;
import com.mojang.blaze3d.platform.NativeImage;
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
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Multiplayer: every saved (and LAN) server is a tile. */
public class GhostServersScreen extends GhostGridScreen {

    private record Icon(byte[] bytes, FaviconTexture texture) {}

    private ServerList servers;
    private ServerStatusPinger pinger;
    private LanServerDetection.LanServerList lanList;
    private LanServerDetection.LanServerDetector lanDetector;
    private final List<LanServer> lan = new ArrayList<>();
    private final Map<ServerData, Icon> icons = new HashMap<>();
    /** Names for the tiles that survive a refresh and a new order. */
    private final Map<ServerData, String> keys = new HashMap<>();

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
        for (int i = 0; i < servers.size(); i++) {
            ServerList list = servers;
            ServerPings.ping(servers.get(i), pinger, list::save);
        }
    }

    private void stop() {
        if (lanDetector != null) lanDetector.interrupt();
        lanDetector = null;
        lanList = null;
        if (pinger != null) pinger.removeAll();
        pinger = null;
        icons.values().forEach(icon -> icon.texture().close());
        icons.clear();
        keys.clear();
        servers = null;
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
        if (servers == null || servers.size() == 0 && lan.isEmpty()) {
            return tr("Dodaj pierwszy serwer kafelkiem z plusem", "Add your first server with the plus tile");
        }
        int up = lan.size(), waiting = 0, players = 0, all = servers.size() + lan.size();
        for (int i = 0; i < servers.size(); i++) {
            ServerData data = servers.get(i);
            if (ServerPings.answered(data)) {
                up++;
                if (data.players != null) players += data.players.online();
            } else if (!ServerPings.unreachable(data)) waiting++;
        }
        String count = polish ? all + " " + MenuText.count(all, "serwer", "serwery", "serwerów")
                : all + (all == 1 ? " server" : " servers");
        if (waiting > 0) return count + tr("  ·  sprawdzam ", "  ·  checking ") + waiting;
        return count + "  ·  " + up + tr(MenuText.count(up, " działa", " działają", " działa"), " online") + "  ·  "
                + MenuText.number(players) + tr(MenuText.count(players, " gracz", " graczy", " graczy"),
                players == 1 ? " player" : " players");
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

    private void join(Screen from, ServerData data) {
        ConnectScreen.startConnecting(from, Minecraft.getInstance(), ServerAddress.parseString(data.ip), data,
                false, null);
    }

    @Override
    protected List<Sort> sorts() {
        return List.of(new Sort(tr("Moja kolejność", "My order"), null),
                new Sort(tr("Najwięcej graczy", "Most players"), Comparator.comparingInt(t -> -t.info().players())),
                new Sort(tr("Najniższy ping", "Lowest ping"),
                        Comparator.comparingLong(t -> t.info().ping() < 0 ? Long.MAX_VALUE : t.info().ping())),
                new Sort(tr("Nazwa", "Name"), Comparator.comparing(Tile::name, String.CASE_INSENSITIVE_ORDER)));
    }

    private String key(ServerData data) {
        return keys.computeIfAbsent(data, d -> {
            int n = 0;
            while (keys.containsValue(d.ip + " " + n)) n++;
            return d.ip + " " + n;
        });
    }

    private Info info(ServerData data) {
        boolean answered = ServerPings.answered(data), off = ServerPings.unreachable(data);
        int players = answered && data.players != null ? data.players.online() : -1;
        int most = answered && data.players != null ? data.players.max() : 0;
        long ping = answered ? data.ping : -1;
        List<String[]> facts = new ArrayList<>();
        facts.add(new String[]{tr("Adres", "Address"), data.ip});
        if (off) facts.add(new String[]{"Status", tr("Niedostępny", "Offline")});
        if (players >= 0) facts.add(new String[]{tr("Gracze", "Players"),
                MenuText.number(players) + (most > 0 ? " / " + MenuText.number(most) : "")});
        if (ping >= 0) facts.add(new String[]{"Ping", ping + " ms"});
        String version = answered ? MenuText.plain(data.version) : "";
        if (!version.isEmpty()) facts.add(new String[]{tr("Wersja", "Version"), version});
        long joined = MenuStore.joinedAt(data.ip);
        if (joined > 0) facts.add(new String[]{tr("Ostatnio", "Last joined"), MenuText.ago(joined)});
        String side = off ? tr("Niedostępny", "Offline") : answered ? "" : tr("Sprawdzam...", "Pinging...");
        return new Info("s:" + data.ip, data.ip + " " + MenuText.plain(answered ? data.motd : null),
                answered ? data.motd : null, data.ip, players, most, ping, !off && !answered, side, facts,
                answered && data.playerList != null ? data.playerList : List.of());
    }

    @Override
    protected List<Tile> tiles() {
        List<Tile> tiles = new ArrayList<>();
        tiles.add(new Tile("+", tr("Dodaj serwer", "Add server"), "", null, -1, 0, this::add, List.of(), Info.NONE));
        if (servers == null) return tiles;
        for (int i = 0; i < servers.size(); i++) {
            ServerData data = servers.get(i);
            Runnable play = () -> join(this, data);
            tiles.add(new Tile(key(data), data.name, ServerPings.brief(data), icon(data), 0, ServerPings.colour(data),
                    play, actions(
                    new Action(tr("Dołącz", "Join"), Msdf.PLAY, false, play),
                    new Action(tr("Kopiuj adres", "Copy address"), Msdf.COPY, false, () -> {
                        Minecraft.getInstance().keyboardHandler.setClipboard(data.ip);
                        say(tr("Skopiowano adres", "Address copied"));
                    }),
                    new Action(tr("Edytuj", "Edit"), -1, false, () -> edit(data)),
                    new Action(tr("Usuń", "Delete"), Msdf.TRASH, true, () -> delete(data))), info(data)));
        }
        for (LanServer server : lan) {
            ServerData data = new ServerData(server.getMotd(), server.getAddress(), ServerData.Type.LAN);
            tiles.add(new Tile("lan " + server.getAddress(), server.getMotd(), "LAN", null, Msdf.GLOBE,
                    ServerPings.GOOD, () -> join(this, data), List.of(), new Info("", server.getAddress(), null,
                    tr("Świat otwarty w Twojej sieci", "A world open on your network"), -1, 0, -2, false, "LAN",
                    List.of(), List.of())));
        }
        return tiles;
    }

    @Override
    protected boolean movable(Tile tile) {
        return keys.containsValue(tile.key());
    }

    @Override
    protected void move(String key, String to) {
        int from = -1, target = -1;
        for (int i = 0; i < servers.size(); i++) {
            String name = key(servers.get(i));
            if (name.equals(key)) from = i;
            if (name.equals(to)) target = i;
        }
        if (from < 0 || target < 0) return;
        for (int i = from; i != target; i += Integer.signum(target - from)) {
            servers.swap(i, i + Integer.signum(target - from));
        }
    }

    @Override
    protected void moved() {
        if (servers != null) servers.save();
    }

    @Override
    protected void refresh() {
        stop();
        start();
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
                new Button(tr("Odśwież", "Refresh"), this::refresh),
                // an anonymous subclass is not swapped back to this page
                new Button(tr("Klasyczna lista", "Classic list"),
                        () -> mc.setScreenAndShow(new JoinMultiplayerScreen(this) {})));
    }
}
