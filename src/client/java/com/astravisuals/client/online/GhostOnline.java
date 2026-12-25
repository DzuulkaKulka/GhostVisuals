package com.astravisuals.client.online;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * One switch for both online features: the "in game now" number on the website and the ghost by the
 * nicks of people who play with GhostVisuals.
 *
 * <p>Alone, only a random id (new at every start) is sent. With other players around, a digest of the
 * player's id goes with it, and the site answers which of the players nearby also have the switch on;
 * the server address and nick are never sent. That digest is only sent once the player was told about it.
 *
 * <p>The switch lives in its own files, so importing someone's config can never turn it back on.
 */
public final class GhostOnline {
    private static final String API = "https://ghostvisuals.xyz/api/index.php?a=";
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("astravisuals");
    /** The name is from the time this was only the counter: whoever switched that off stays off. */
    private static final Path OFF = DIR.resolve("online-counter.off");
    private static final Path TOLD = DIR.resolve("online-icon.told");

    private static final String SESSION = UUID.randomUUID().toString().replace("-", "");
    private static final int MOST = 200;
    private static final long ALONE = 60_000, COMPANY = 30_000, NEW_FACE = 15_000;

    private static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("astravisuals", "badge")
    );
    private static final Component BADGE = Component.literal("\uE000\uE001")
            .setStyle(Style.EMPTY.withFont(FONT).withColor(0xFFFFFF).withShadowColor(0));

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();

    private static volatile boolean on;
    private static volatile boolean told;
    private static boolean telling;
    private static volatile Set<UUID> users = Set.of();
    private static volatile int online;
    private static ScheduledExecutorService timer;

    // only touched by the timer's thread
    private static Set<UUID> asked = Set.of();
    private static long lastSent;

    private GhostOnline() {}

    public static void start() {
        on = !Files.exists(OFF);
        told = Files.exists(TOLD);
        timer = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "ghostvisuals-online");
            thread.setDaemon(true);
            return thread;
        });
        timer.scheduleWithFixedDelay(GhostOnline::tick, 20, 5, TimeUnit.SECONDS);
    }

    public static boolean isOn() {
        return on;
    }

    public static String hint() {
        if (!on) return "Off: no icons, nothing is sent";
        return online > 0 ? "Icon by nicks, " + online + " playing now" : "Icon by nicks and online counter";
    }

    public static void set(boolean value) {
        if (on == value) return;
        on = value;
        try {
            if (value) {
                Files.deleteIfExists(OFF);
            } else {
                Files.createDirectories(DIR);
                Files.writeString(OFF, "off");
            }
        } catch (IOException e) {
            com.astravisuals.AstraMod.LOGGER.warn("Could not save the online switch", e);
        }
        timer.execute(value ? () -> {
            lastSent = 0;
            tick();
        } : () -> {
            users = Set.of();
            online = 0;
            JsonObject body = new JsonObject();
            body.addProperty("id", SESSION);
            body.addProperty("off", 1);
            post("here", body);
        });
    }

    /** The name with the ghost in front of it, when this player has GhostVisuals and the switch on. */
    public static Component badge(Component name, UUID player) {
        if (!on || name == null) return name;
        var self = Minecraft.getInstance().player;
        boolean ours = self != null && self.getUUID().equals(player);
        return ours ? told ? join(name) : name : users.contains(player) ? join(name) : name;
    }

    private static Component join(Component name) {
        return Component.empty().append(BADGE).append(name);
    }

    private static void tick() {
        try {
            if (!on) return;
            long now = System.nanoTime() / 1_000_000L;
            Around around = Minecraft.getInstance().submit(GhostOnline::look).get(4, TimeUnit.SECONDS);
            boolean company = told && around != null && !around.others.isEmpty();
            long since = lastSent == 0 ? Long.MAX_VALUE : now - lastSent;
            if (!company) {
                users = Set.of();
                asked = Set.of();
                if (since < ALONE) return;
                lastSent = now;
                JsonObject body = new JsonObject();
                body.addProperty("id", SESSION);
                count(post("ping", body));
                return;
            }
            boolean newFace = !asked.containsAll(around.others);
            if (since < (newFace ? NEW_FACE : COMPANY)) return;
            lastSent = now;

            Map<String, UUID> digests = new HashMap<>();
            JsonArray ask = new JsonArray();
            for (UUID id : around.others) {
                String digest = digest(id);
                digests.put(digest, id);
                ask.add(digest);
            }
            JsonObject body = new JsonObject();
            body.addProperty("id", SESSION);
            body.addProperty("me", digest(around.self));
            body.add("ask", ask);
            JsonObject answer = post("here", body);
            count(answer);
            if (answer == null || !answer.has("with")) return; // keep what was known, ask again later
            Set<UUID> found = new HashSet<>();
            answer.getAsJsonArray("with").forEach(e -> {
                UUID id = digests.get(e.getAsString());
                if (id != null) found.add(id);
            });
            asked = around.others;
            if (on) users = Set.copyOf(found);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // the game is loading or the answer made no sense: next time
        }
    }

    private record Around(UUID self, Set<UUID> others) {}

    /** On the game's thread: who is here, players in sight first. */
    private static Around look() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return null;
        UUID self = mc.player.getUUID();
        Set<UUID> all = new LinkedHashSet<>();
        for (var player : mc.level.players()) all.add(player.getUUID());
        for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) all.add(info.getProfile().id());
        all.remove(self);
        List<UUID> list = new ArrayList<>(all);
        Set<UUID> others = new LinkedHashSet<>(list.subList(0, Math.min(MOST, list.size())));
        if (!told && !telling && !others.isEmpty()) tell(mc);
        return new Around(self, others);
    }

    /** Once: what is sent and where to switch it off. */
    private static void tell(Minecraft mc) {
        Component text = Component.empty().append(BADGE).append(Component.literal(
                "GhostVisuals players now see a ghost by each other's nicks. The mod sends a coded form of your "
                + "player ID to ghostvisuals.xyz for this. To turn it off: mod menu, three dots, GhostVisuals online.")
                .withColor(0xC8CBFF));
        //#if 26.2
        mc.player.sendSystemMessage(text);
        //#else
        //$ mc.player.displayClientMessage(text, false);
        //#endif
        try {
            Files.createDirectories(DIR);
            Files.writeString(TOLD, "told");
        } catch (IOException e) {
            com.astravisuals.AstraMod.LOGGER.warn("Could not save the online notice", e);
        }
        telling = true;
        // time to read it and switch it off before anything is sent
        timer.schedule(() -> { told = true; }, 60, TimeUnit.SECONDS);
    }

    private static void count(JsonObject answer) {
        if (on && answer != null && answer.has("online")) online = answer.get("online").getAsInt();
    }

    private static String digest(UUID player) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(("ghostvisuals|" + player).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonObject post(String action, JsonObject body) {
        try {
            HttpResponse<String> answer = HTTP.send(HttpRequest.newBuilder(URI.create(API + action))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "GhostVisuals/1.0")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                    HttpResponse.BodyHandlers.ofString());
            return answer.statusCode() == 200 ? JsonParser.parseString(answer.body()).getAsJsonObject() : null;
        } catch (IOException | RuntimeException e) {
            return null; // offline or site down: try again later
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
