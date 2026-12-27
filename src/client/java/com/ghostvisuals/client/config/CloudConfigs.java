package com.ghostvisuals.client.config;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.GhostMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Share a config as a short code and import one from a code. The mod only talks to the public domain;
 * the database lives behind the website API and no credentials or server addresses are in this jar.
 */
public final class CloudConfigs {
    private static final String API = "https://ghostvisuals.xyz/api/index.php";
    private static final int MAX_BYTES = 65536;
    private static final long COOLDOWN_MS = 1_500L;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();

    private static volatile boolean busy;
    private static volatile long lastCall;
    /** Per action (share / import): time until which the server told us to wait; no requests are sent before it. */
    private static final long[] BLOCKED_UNTIL = new long[2];
    private static final int SHARE = 0, IMPORT = 1;

    private CloudConfigs() {}

    /** Result passed back from a worker thread: message to show and whether it is an error. */
    public record Result(String message, boolean error, String code) {}

    public static boolean isBusy() {
        return busy;
    }

    /** Cleans a typed or pasted code: letters and digits only, upper case, 8 characters max. */
    public static String cleanCode(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        return s.length() > 8 ? s.substring(0, 8) : s;
    }

    public static void share(String configName, Consumer<Result> done) {
        if (!gate(SHARE, done)) return;
        String text = ConfigManager.shareText(configName);
        if (text == null) {
            finish(done, new Result(Lang.t("Could not read the config"), true, null));
            return;
        }
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        if (body.length > MAX_BYTES) {
            finish(done, new Result(Lang.t("Config is too big to share"), true, null));
            return;
        }
        run(() -> {
            HttpRequest req = HttpRequest.newBuilder(URI.create(API + "?a=save"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "GhostVisuals/1.0")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
                String code = o.has("code") ? cleanCode(o.get("code").getAsString()) : "";
                if (code.length() == 8) return new Result(Lang.t("Code ") + code + Lang.t(" copied"), false, code);
                return new Result(Lang.t("Unexpected server answer"), true, null);
            }
            return failure(SHARE, res);
        }, done);
    }

    public static void load(String rawCode, String nameBase, Consumer<Result> done) {
        String code = cleanCode(rawCode);
        if (code.length() != 8) {
            done.accept(new Result(Lang.t("A code has 8 characters"), true, null));
            return;
        }
        if (!gate(IMPORT, done)) return;
        run(() -> {
            HttpRequest req = HttpRequest.newBuilder(URI.create(API + "?a=load&code=" + URLEncoder.encode(code, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "GhostVisuals/1.0")
                    .GET().build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return failure(IMPORT, res);
            if (res.body().length() > MAX_BYTES * 2) return new Result(Lang.t("Config is too big"), true, null);
            // imported on the game thread by the caller; here we only hand the text over
            return new Result(res.body(), false, code);
        }, done);
    }

    private static boolean gate(int kind, Consumer<Result> done) {
        long now = System.currentTimeMillis();
        long blocked = BLOCKED_UNTIL[kind] - now;
        if (blocked > 0) {
            String what = kind == SHARE ? Lang.t("Sharing") : "Import";
            done.accept(new Result(what + Lang.t(" is limited for ") + friendly((blocked + 999L) / 1000L), true, null));
            return false;
        }
        if (busy) {
            done.accept(new Result(Lang.t("Please wait..."), true, null));
            return false;
        }
        if (now - lastCall < COOLDOWN_MS) {
            long left = (COOLDOWN_MS - (now - lastCall) + 999L) / 1000L;
            done.accept(new Result(Lang.t("Wait ") + left + Lang.t(" s before the next request"), true, null));
            return false;
        }
        busy = true;
        lastCall = now;
        return true;
    }

    private static void finish(Consumer<Result> done, Result r) {
        busy = false;
        lastCall = 0L;
        done.accept(r);
    }

    private interface Job {
        Result call() throws Exception;
    }

    private static void run(Job job, Consumer<Result> done) {
        Thread t = new Thread(() -> {
            Result r;
            try {
                r = job.call();
            } catch (java.net.http.HttpTimeoutException | java.net.ConnectException e) {
                r = new Result(Lang.t("Cannot reach ghostvisuals.xyz"), true, null);
            } catch (Exception e) {
                GhostMod.LOGGER.warn("Cloud config request failed: {}", e.toString());
                r = new Result(Lang.t("Cloud request failed"), true, null);
            } finally {
                busy = false;
            }
            done.accept(r);
        }, "GhostVisuals-cloud");
        t.setDaemon(true);
        t.start();
    }

    private static Result failure(int kind, HttpResponse<String> res) {
        return switch (res.statusCode()) {
            case 404 -> new Result(Lang.t("No config with that code"), true, null);
            case 429 -> {
                String wait = res.headers().firstValue("Retry-After").orElse("");
                long secs = wait.matches("\\d{1,6}") ? Long.parseLong(wait) : 60L;
                BLOCKED_UNTIL[kind] = System.currentTimeMillis() + secs * 1000L;
                String tail = Lang.t(" Try again in ") + friendly(secs);
                yield new Result(Lang.t("Too many requests.") + tail, true, null);
            }
            case 413 -> new Result(Lang.t("Config is too big to share"), true, null);
            default -> new Result(Lang.t("Server error (") + res.statusCode() + ")", true, null);
        };
    }

    private static String friendly(long sec) {
        if (sec < 90) return sec + " s";
        if (sec < 5400) return (sec + 59) / 60 + " min";
        return (sec + 3599) / 3600 + " h";
    }
}
