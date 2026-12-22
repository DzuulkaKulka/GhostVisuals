package com.astravisuals.client.module.modules.player;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The "in game now" number on the website. While on, sends a random id once a minute; the id is new at
 * every start and nothing about the player, account or server goes with it. Switching it off is kept in
 * its own file, so importing someone's config can never turn it back on.
 */
public final class OnlineCounter extends Module {
    private static final URI PING = URI.create("https://ghostvisuals.xyz/api/index.php?a=ping");
    private static final Path OFF = FabricLoader.getInstance().getConfigDir().resolve("astravisuals")
            .resolve("online-counter.off");
    private static final String BODY = "{\"id\":\"" + UUID.randomUUID().toString().replace("-", "") + "\"}";

    private volatile boolean sending;

    public OnlineCounter() {
        super("OnlineCounter", "Counts you as online on ghostvisuals.xyz (random id, no nick). Off sends nothing",
                Category.PLAYER);
        if (!Files.exists(OFF)) {
            enableSilently();
            sending = true;
        }
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
        var timer = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "ghostvisuals-online");
            thread.setDaemon(true);
            return thread;
        });
        timer.scheduleWithFixedDelay(() -> {
            if (!sending) return;
            try {
                http.send(HttpRequest.newBuilder(PING).timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "GhostVisuals/1.0")
                        .POST(HttpRequest.BodyPublishers.ofString(BODY)).build(),
                        HttpResponse.BodyHandlers.discarding());
            } catch (IOException ignored) {
                // offline or site down: try again next minute
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, 20, 60, TimeUnit.SECONDS);
    }

    @Override
    public boolean isSaved() {
        return false;
    }

    @Override
    protected void onEnable() {
        sending = true;
        try {
            Files.deleteIfExists(OFF);
        } catch (IOException e) {
            com.astravisuals.AstraMod.LOGGER.warn("Could not save the online counter switch", e);
        }
    }

    @Override
    protected void onDisable() {
        sending = false;
        try {
            Files.createDirectories(OFF.getParent());
            Files.writeString(OFF, "off");
        } catch (IOException e) {
            com.astravisuals.AstraMod.LOGGER.warn("Could not save the online counter switch", e);
        }
    }
}
