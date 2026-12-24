package com.astravisuals.client.gui;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Asking servers how they are, for the server page, the forms and the main menu. */
final class ServerPings {

    static final int GOOD = 0x6BE38A, SLOW = 0xFFD966, OTHER = 0xFFB347, OFF = 0xFF6464, WAIT = 0x9A9DAA;

    /**
     * Name lookups and connecting can block, up to half a minute for an address that never answers, so
     * they never run on the game thread. There are plenty of threads so that a few dead addresses
     * cannot hold up everyone else; idle ones go away.
     */
    private static final ThreadPoolExecutor PINGS = new ThreadPoolExecutor(48, 48, 10, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> {
        Thread thread = new Thread(task, "Ghost server ping");
        thread.setDaemon(true);
        return thread;
    });

    static {
        PINGS.allowCoreThreadTimeOut(true);
    }

    private ServerPings() {}

    static void ping(ServerData data, ServerStatusPinger with, Runnable changed) {
        Minecraft mc = Minecraft.getInstance();
        data.setState(ServerData.State.PINGING);
        data.ping = -1;
        data.motd = CommonComponents.EMPTY;
        EventLoopGroupHolder group = EventLoopGroupHolder.remote(mc.options.useNativeTransport());
        PINGS.submit(() -> {
            try {
                with.pingServer(data, () -> mc.execute(changed), () -> data.setState(
                        data.protocol == SharedConstants.getCurrentVersion().protocolVersion()
                                ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE), group);
            } catch (Exception e) {
                data.setState(ServerData.State.UNREACHABLE);
            }
        });
    }

    static boolean unreachable(ServerData data) {
        return data.state() == ServerData.State.UNREACHABLE
                || data.motd != null && data.motd.getContents() instanceof TranslatableContents text
                && text.getKey().startsWith("multiplayer.status.cannot");
    }

    static boolean answered(ServerData data) {
        return !unreachable(data) && (data.state() == ServerData.State.SUCCESSFUL
                || data.state() == ServerData.State.INCOMPATIBLE);
    }

    static int colour(ServerData data) {
        if (unreachable(data)) return OFF;
        if (!answered(data)) return WAIT;
        return data.state() == ServerData.State.INCOMPATIBLE ? OTHER : data.ping > 180 ? SLOW : GOOD;
    }

    /** "45 os. · 23 ms", or what is wrong. */
    static String brief(ServerData data) {
        if (unreachable(data)) return MenuText.tr("Niedostępny", "Offline");
        if (!answered(data)) return MenuText.tr("Sprawdzam...", "Pinging...");
        int online = data.players == null ? -1 : data.players.online();
        String players = online < 0 ? "" : online < 1000 ? online + MenuText.tr(" os.", " on")
                : (online + 500) / 1000 + MenuText.tr(" tys.", "k");
        String delay = data.ping >= 0 ? data.ping + " ms" : "";
        return players.isEmpty() || delay.isEmpty() ? players + delay : players + " · " + delay;
    }

    /** A single server that is asked on its own, away from any list. */
    static final class Probe {
        final ServerData data;
        private final ServerStatusPinger pinger = new ServerStatusPinger();
        private long ticked;

        Probe(ServerData data) {
            this.data = data;
            ping(data, pinger, () -> {});
        }

        /** Lets waiting answers in; called while drawing. */
        void tick() {
            long now = System.currentTimeMillis();
            if (now - ticked < 50) return;
            ticked = now;
            pinger.tick();
        }

        void close() {
            pinger.removeAll();
        }
    }
}
