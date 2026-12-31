package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.ImgSdf;
import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Sdf;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * A Dynamic Island: a glass capsule that morphs on springs between an idle pill, a compact
 * now-playing view, a module notification and a large player card (new track, mouse held over it in
 * chat, or the layout editor). A notification during music splits the cover off into its own bubble.
 * The time and ping sit beside it like a phone status bar. Combat gets its own small red tile to the
 * right of the ping, so the island keeps showing whatever it was showing.
 */
public final class Island extends HudElement {

    private enum Mode { IDLE, COMPACT, NOTIFICATION, EXPANDED }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final float SIDE_W = 34f;
    /** Height of the small states; the status bar is centred on it. */
    private static final float PILL_H = 16f;
    /** A notification is one line, so the capsule barely changes its size for it. */
    private static final float NOTE_H = 18f, NOTE_TEXT = 19f, NOTE_SWITCH = 14f;
    private static final float IDLE_W = 56f;
    private static final String BRAND = "GhostVisuals";
    private static final float MARK = 12f, MARK_GAP = 2.5f;
    private static final float COMPACT_W = 92f;
    private static final float BUBBLE_GAP = 4f;
    private static final long CONTENT_DELAY = 70_000_000L;
    private static final long HOVER_DELAY = 300_000_000L;

    private final Spring sw = new Spring(IDLE_W);
    private final Spring sh = new Spring(PILL_H);
    private final Spring split = new Spring(0f);
    /** Content opacity per {@link Mode}: old content leaves fast, new content waits for the shape. */
    private static final Mode[] MODES = Mode.values();
    private final float[] shown = new float[MODES.length];

    private float levelS;
    private long lastNanos;
    private boolean init;

    private String lastTitle = "";
    private String compactLabel = BRAND;
    private float compactWidth = COMPACT_W;
    private float expandedWidth = 168f;
    private String cardSong = "", cardAuthor = "", cardTitle = "", cardArtist = "";
    private float labelWidth;

    /** Longest song name in the small capsule and on the card; only longer ones end with dots. */
    private static final float LABEL_MAX = 150f, CARD_MAX = 190f;
    /** Cover on the left and bars on the right of the card, with the gaps around them. */
    private static final float CARD_LEFT = 39f, CARD_SIDES = CARD_LEFT + 30f;
    private String label = BRAND;
    private float labelLimit, cardLimit;

    private void fitLabel(String text) {
        label = text;
        compactLabel = fit(Msdf.Face.MEDIUM, text, 7f, labelLimit);
        labelWidth = HudStyle.width(Msdf.Face.MEDIUM, compactLabel, 7f);
        compactWidth = labelWidth + 38f;
    }

    private void fitCard(String song, String artist) {
        cardSong = song;
        cardAuthor = artist;
        cardTitle = fit(Msdf.Face.MEDIUM, song, 7.5f, cardLimit);
        cardArtist = fit(Msdf.Face.REGULAR, artist, 6.5f, cardLimit);
        float content = Math.max(HudStyle.width(Msdf.Face.MEDIUM, cardTitle, 7.5f),
                HudStyle.width(Msdf.Face.REGULAR, cardArtist, 6.5f));
        expandedWidth = Math.max(content + CARD_SIDES, 84f);
    }

    /** The whole text when it fits, otherwise as much of it as possible with dots at the end. */
    private static String fit(Msdf.Face face, String text, float em, float limit) {
        int end = Math.min(120, text.length());
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        while (true) {
            String out = end == text.length() ? text : text.substring(0, end).stripTrailing() + "...";
            if (end == 0 || HudStyle.width(face, out, em) <= limit) return out;
            end = text.offsetByCodePoints(end, -1);
        }
    }

    /** The island may grow with the song, but never past the window. */
    private void fitWindow(Minecraft mc) {
        float room = mc.getWindow().getGuiScaledWidth() / Math.max(.1f, drawScale()) - 12f;
        float small = Math.clamp(room - 2f * SIDE_W - 38f, 40f, LABEL_MAX), big = Math.clamp(room - CARD_SIDES, 40f, CARD_MAX);
        if (small != labelLimit) {
            labelLimit = small;
            fitLabel(label);
        }
        if (big != cardLimit) {
            cardLimit = big;
            fitCard(cardSong, cardAuthor);
        }
    }
    private long expandUntil;
    private long hoverSince;
    private long modeSince;
    private boolean mediaStarted;

    private Mode mode = Mode.IDLE;
    private float centerW = IDLE_W;
    /** Room for the status bar on each side; closes while the card is open. */
    private float sideW = SIDE_W;
    private float notifW = COMPACT_W;
    private float expandedH = 56f;
    private Notifications.Note note;
    private String noteTitle = "", noteTail = "";

    /** Hit boxes of the transport buttons (screen coordinates), only set while the card is open. */
    public final float[] prevBox = new float[4];
    public final float[] playBox = new float[4];
    public final float[] nextBox = new float[4];
    private boolean controlsShown;

    private final BooleanSetting showTime = option(new BooleanSetting("Show time", true));
    private final BooleanSetting showPing = option(new BooleanSetting("Show ping", true));
    private final BooleanSetting notifications = option(new BooleanSetting("Notifications", true));
    private final BooleanSetting trackPopup = option(new BooleanSetting("Track popup", true));
    private final BooleanSetting combatAlert = option(new BooleanSetting("Combat alert", true));
    private final BooleanSetting durabilityAlert = option(new BooleanSetting("Durability alert", true)).showWhen(notifications::get);
    private final NumberSetting durabilityBelow = option(new NumberSetting("Alert below", 5f, 1f, 50f, 1f, "%"))
            .showWhen(() -> notifications.get() && durabilityAlert.get());
    private final BooleanSetting nowPlaying = option(new BooleanSetting("Now playing", true));

    private final ModeSetting bossbar = option(new ModeSetting("Bossbar",
            new String[]{"Below bossbar", "Hide bossbar", "Hide island", "Ignore"}, 0));
    private final BooleanSetting tabBelow = option(new BooleanSetting("Tab below island", true));
    private float bossShift;

    public static final int LYRICS_OFF = 0, LYRICS_BELOW = 1, LYRICS_TITLE = 2;
    private final ModeSetting lyricsMode = option(new ModeSetting("Lyrics", new String[]{"Off", "Below", "Song title"}, 0));
    private final LyricTicker ticker = new LyricTicker();
    private static final float HUMP = 10.5f, LYRIC_EM = 6.5f, LYRIC_MAX = 150f;
    private float pillH = PILL_H, hump, humpW = 40f;

    public int lyricsMode() {
        return lyricsMode.getIndex();
    }

    public void setLyricsMode(int mode) {
        lyricsMode.setIndex(mode);
    }

    /** Capsule box on screen as x, y, width, height (without the status bar), for dropping the lyrics onto it. */
    float[] capsule() {
        float s = drawScale();
        return new float[]{dx + sideW * s, dy, centerW * s, h * s};
    }

    @Override
    public float anchorY(int sh) {
        return super.anchorY(sh) + bossShift;
    }

    /** True while a server boss bar is on screen and the island is set to get out of its way by hiding. */
    public boolean hiddenByBoss() {
        return bossbar.getIndex() == BossBars.HIDE_ISLAND && BossBars.active();
    }

    /** True while the island is on screen and the player list should open under it. */
    boolean pushesTab(long now) {
        return tabBelow.get() && placed && isShown() && !hiddenByBoss() && now - lastNanos < 500_000_000L;
    }

    /** Whether combat messages from the server are moved to the island. */
    public boolean combatAlerts() {
        return combatAlert.get();
    }

    public Island(BooleanSetting vis) {
        super("island", "Island", vis, H.CENTER, V.TOP, 0f, 5f, null);
        trackPopup.showWhen(nowPlaying::get);
    }

    // ── Layout ────────────────────────────────────────────────────────

    @Override
    public void measure(Minecraft mc, boolean editor) {
        if (!mediaStarted) {
            mediaStarted = true;
            MediaBridge.get().start();
        }
        MediaBridge media = MediaBridge.get();
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1f / 60f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;

        String song = media.hasSession() ? media.title().strip() : BRAND;
        String artistName = media.hasSession() ? media.artist().strip() : Lang.t("Nothing playing");
        fitWindow(mc);
        if (!song.equals(cardSong) || !artistName.equals(cardAuthor)) fitCard(song, artistName);

        // A new track opens the card for a moment.
        boolean session = media.hasSession() && nowPlaying.get();
        String title = session ? media.title() : "";
        if (session && title.isBlank() && !lastTitle.isBlank()) fitLabel(BRAND);
        if (!title.equals(lastTitle)) {
            if (init && !title.isEmpty() && trackPopup.get()) expandUntil = now + 3_200_000_000L;
            lastTitle = title;
            if (!title.isBlank()) fitLabel(title.strip());
        }

        ticker.update(lyricsMode.getIndex() != LYRICS_OFF, editor, now);
        boolean lyricTitle = lyricsMode.getIndex() == LYRICS_TITLE && ticker.has();
        boolean lyricBelow = lyricsMode.getIndex() == LYRICS_BELOW && ticker.has();

        Notifications.Note active = notifications.get() ? Notifications.active() : null;
        if (active != null) {
            if (note != active) {
                note = active;
                fitNote();
            }
        }

        Mode next;
        // With lyrics attached the editor shows the small capsule, so the preview matches the game.
        if (editor && lyricsMode.getIndex() != LYRICS_OFF) next = Mode.COMPACT;
        else if (editor || held(mc, now)) next = Mode.EXPANDED;
        else if (active != null) next = Mode.NOTIFICATION;
        else if (now < expandUntil) next = Mode.EXPANDED;
        else next = session ? Mode.COMPACT : Mode.IDLE;

        boolean fighting = Combat.active();
        if (fighting) updateCombatView();
        combatShown += ((fighting ? 1f : 0f) - combatShown) * (1f - (float) Math.exp(-14f * dt));
        if (next != mode) {
            // growing bounces like iOS, shrinking settles almost without overshoot
            boolean grows = width(next) > width(mode);
            sw.tune(grows ? 0.45f : 0.38f, grows ? 0.68f : 0.86f);
            sh.tune(grows ? 0.45f : 0.38f, grows ? 0.72f : 0.9f);
            // a notification comes and goes quietly, without the bounce
            if (next == Mode.NOTIFICATION) {
                sw.tune(0.34f, 0.95f);
                sh.tune(0.34f, 0.95f);
            }
            mode = next;
            modeSince = now;
        }
        BossBars.mode = bossbar.getIndex();
        {
            int screenH = mc.getWindow().getGuiScaledHeight(), screenW = mc.getWindow().getGuiScaledWidth();
            float baseY = super.anchorY(screenH);
            float centre = dx + sw() * .5f;
            boolean overBars = Math.abs(centre - screenW * .5f) < 91f + sw() * .5f;
            float want = bossbar.getIndex() == BossBars.BELOW && BossBars.active() && overBars && !editor
                    ? Math.max(0f, BossBars.bottom(screenH) - baseY) : 0f;
            bossShift += (want - bossShift) * (1f - (float) Math.exp(-10f * dt));
            if (Math.abs(want - bossShift) < .05f) bossShift = want;
        }
        expandedH = media.hasSession() && media.duration() > 0f ? 64f : 54f;
        float targetH = height(mode);
        if (lyricBelow) humpW = Math.min(LYRIC_MAX, ticker.width(LYRIC_EM)) + 16f;
        lyricCompactW = lyricTitle ? Math.clamp(ticker.width(7f), 40f, LYRIC_MAX) + 38f : 0f;
        if (!init) {
            sw.set(width(mode));
            sh.set(targetH);
            split.tune(0.5f, 0.75f);
            init = true;
        }
        centerW = Math.max(24f, sw.update(width(mode), dt));
        pillH = Math.max(12f, sh.update(targetH, dt));
        hump += ((lyricBelow ? HUMP : 0f) - hump) * (1f - (float) Math.exp(-11f * dt));
        bumpShownW += (humpW - bumpShownW) * (1f - (float) Math.exp(-12f * dt));
        split.update(mode == Mode.NOTIFICATION && session ? 1f : 0f, dt);

        for (Mode m : MODES) {
            int i = m.ordinal();
            boolean on = m == mode && now - modeSince >= CONTENT_DELAY;
            shown[i] += ((on ? 1f : 0f) - shown[i]) * (1f - (float) Math.exp((on ? -14f : -34f) * dt));
        }

        sideW = SIDE_W * (1f - shown[Mode.EXPANDED.ordinal()]);
        w = centerW + sideW * 2f;
        h = pillH + (hump > .2f ? hump : 0f);

        float raw = media.isAvailable() ? media.level() : 0f;
        float lvl = media.isPlaying() ? Math.min(1f, (float) Math.pow(Math.max(0f, raw), 0.55) * 1.6f) : 0f;
        levelS += (lvl - levelS) * (lvl > levelS ? 0.5f : 0.08f);
    }

    /** True while the island reports worn out armor itself. */
    boolean watchesArmor() {
        return isShown() && notifications.get() && durabilityAlert.get();
    }

    float durabilityLimit() {
        return durabilityBelow.get() / 100f;
    }

    private float lyricCompactW, bumpShownW = 40f;

    private float height(Mode m) {
        return switch (m) {
            case IDLE, COMPACT -> PILL_H;
            case NOTIFICATION -> NOTE_H;
            case EXPANDED -> expandedH;
        };
    }

    private float width(Mode m) {
        float base = baseWidth(m);
        if (m == Mode.COMPACT && lyricCompactW > 0f) base = Math.max(COMPACT_W, lyricCompactW);
        // the capsule always stays wider than the hill under it
        if (lyricsMode.getIndex() == LYRICS_BELOW && ticker.has()) base = Math.max(base, humpW + 26f);
        return base;
    }

    private float baseWidth(Mode m) {
        return switch (m) {
            case IDLE -> Math.max(IDLE_W, MARK + MARK_GAP + HudStyle.width(Msdf.Face.MEDIUM, BRAND, 7f) + 16f);
            case COMPACT -> compactWidth;
            case NOTIFICATION -> notifW;
            case EXPANDED -> expandedWidth;
        };
    }

    /** The touch-and-hold of a phone: keep the mouse on the island while the chat is open. */
    private boolean held(Minecraft mc, long now) {
        if (!(mc.gui.screen() instanceof ChatScreen) || !placed) {
            hoverSince = 0L;
            return false;
        }
        var window = mc.getWindow();
        double mx = mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
        double my = mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
        float left = dx + sideW * drawScale();
        if (mx < left || mx > left + centerW * drawScale() || my < dy || my > dy + h * drawScale()) {
            hoverSince = 0L;
            return false;
        }
        if (hoverSince == 0L) hoverSince = now;
        return now - hoverSince >= HOVER_DELAY;
    }

    // ── Helpers ───────────────────────────────────────────────────────

    private static int latency(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return -1;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }

    private static int bars(int latency) {
        if (latency < 150) return 4;
        if (latency < 300) return 3;
        if (latency < 600) return 2;
        return 1;
    }

    private void statusBar(GuiGraphicsExtractor ctx, Minecraft mc, float left, float right, float cy, float alpha) {
        if (alpha <= 0.02f) return;
        if (showTime.get()) {
            String time = LocalTime.now().format(TIME);
            float tx = left - 7f - HudStyle.width(Msdf.Face.MEDIUM, time, 7.5f);
            HudStyle.text(ctx, Msdf.Face.MEDIUM, time, tx, cy, HudStyle.a(HudStyle.INK, alpha), 7.5f);
        }
        if (showPing.get()) {
            int active = bars(latency(mc));
            for (int i = 0; i < 4; i++) {
                float bh = 2.6f + i * 1.5f;
                float bx = right + 7f + i * 3f, by = cy + 3.5f - bh;
                RenderUtils.rounded(ctx, bx, by, 2f, bh, 0.7f, HudStyle.a(i < active ? HudStyle.INK : 0x55FFFFFF, alpha));
            }
        }
    }

    private void waveform(GuiGraphicsExtractor ctx, float right, float cy, float maxH, float alpha) {
        double t = System.nanoTime() * 1.0e-9;
        int tint = com.ghostvisuals.client.gui.Theme.isMono() ? MediaBridge.get().tint() : com.ghostvisuals.client.gui.Theme.accent();
        int color = HudStyle.a(tint, alpha);
        for (int i = 0; i < 6; i++) {
            float wave = 0.55f + 0.45f * (float) Math.sin(t * (6f + i * 1.9f) + i * 2.1f);
            float bh = 1.4f + levelS * wave * maxH;
            RenderUtils.rounded(ctx, right - 13.4f + i * 2.4f, cy - bh / 2f, 1.4f, bh, 0.7f, color);
        }
    }

    private void cover(GuiGraphicsExtractor ctx, float x, float y, float size, float radius, float alpha) {
        MediaBridge media = MediaBridge.get();
        Identifier art = media.hasSession() ? media.thumbnail() : null;
        if (art != null) {
            ImgSdf.draw(ctx, art, x, y, size, size, radius, ((int) (alpha * 255f) << 24) | 0xFFFFFF);
        } else {
            RenderUtils.rounded(ctx, x, y, size, size, radius, HudStyle.a(0xFF2A2A2E, alpha));
            RenderUtils.lucide(ctx, Msdf.MUSIC, x + size / 2f, y + size / 2f, size * 0.6f, HudStyle.a(HudStyle.MUTED, alpha));
        }
    }

    // ── Drawing ───────────────────────────────────────────────────────

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        Minecraft mc = Minecraft.getInstance();
        controlsShown = false;

        float left = x + sideW, mid = left + centerW / 2f, right = left + centerW;
        // what sits beside the island stays centred on it, also while a notification makes it taller
        float beside = Math.max(0f, Math.min(pillH, NOTE_H) - PILL_H) / 2f;
        float cy = y + beside + PILL_H / 2f;
        float out = Math.max(0f, split.get());

        // the status bar leaves while the card is open
        float side = alpha * (1f - shown[Mode.EXPANDED.ordinal()]) * (mode == Mode.EXPANDED ? 0f : 1f);
        statusBar(ctx, mc, left, right + out * (PILL_H + BUBBLE_GAP), cy, side);

        if (out > 0.02f) bubble(ctx, right, y + beside, out, alpha);
        if (combatShown > 0.02f) {
            // past the ping bars; they leave while the card is open, so the tile moves in next to it
            float bars = showPing.get() ? 18f * (1f - shown[Mode.EXPANDED.ordinal()]) : 0f;
            combat(ctx, right + out * (PILL_H + BUBBLE_GAP) + bars + 5f, y + beside, alpha * combatShown);
        }

        float r = Math.min(pillH / 2f, 18f);
        float depth = h - pillH;
        if (depth > 0f) {
            float half = Math.max(8f, Math.min(bumpShownW / 2f, centerW / 2f - r * .5f));
            com.ghostvisuals.client.gui.Sdf.hump(ctx, left, y, centerW, h, half, depth, 0f, 6f,
                    HudStyle.a(0x38000000, alpha));
            HudStyle.hump(ctx, left, y, centerW, h, half, depth, alpha);
            if (ticker.has() && lyricsMode.getIndex() == LYRICS_BELOW)
                ticker.draw(ctx, mid, y + pillH + depth / 2f - 1.2f, half * 2f - 10f, LYRIC_EM, true,
                        alpha * Math.clamp(depth / HUMP * 1.6f - .6f, 0f, 1f));
        } else {
            RenderUtils.shadow(ctx, left, y, centerW, pillH, r, 6, 0x000000, 0.22f * alpha);
            HudStyle.surface(ctx, left, y, centerW, pillH, r, HudStyle.PANEL, alpha);
        }

        for (Mode m : MODES) {
            float v = shown[m.ordinal()];
            if (v <= 0.02f) continue;
            float cw = width(m);
            float ch = height(m);
            // content is laid out at the final size and scaled with the shape, so it never spills out
            float k = Math.min(1f, Math.min(centerW / cw, pillH / ch)) * (0.85f + 0.15f * v);
            var pose = ctx.pose();
            pose.pushMatrix();
            pose.translate(mid, y + pillH / 2f);
            pose.scale(k, k);
            pose.translate(-cw / 2f, -ch / 2f);
            float a = alpha * v;
            switch (m) {
                case IDLE -> {
                    float tw = HudStyle.width(Msdf.Face.MEDIUM, BRAND, 7f);
                    float start = (cw - tw - MARK - MARK_GAP) / 2f;
                    com.ghostvisuals.client.gui.GhostMark.small(ctx, start + MARK / 2f, ch / 2f, MARK, a);
                    HudStyle.text(ctx, Msdf.Face.MEDIUM, BRAND, start + MARK + MARK_GAP, ch / 2f, HudStyle.a(HudStyle.INK, a), 7f);
                }
                case COMPACT -> {
                    cover(ctx, 3f, 2.5f, 11f, 3.5f, a);
                    if (lyricsMode.getIndex() == LYRICS_TITLE && ticker.has())
                        ticker.draw(ctx, 17f, ch / 2f, cw - 38f, 7f, false, a);
                    else {
                        // A wider capsule (lyrics under it) centres the title, clear of the cover and the bars.
                        float tw = HudStyle.width(Msdf.Face.MEDIUM, compactLabel, 7f);
                        HudStyle.text(ctx, Msdf.Face.MEDIUM, compactLabel,
                                Math.max(17f, Math.min((cw - tw) / 2f, cw - 22f - tw)),
                                ch / 2f, HudStyle.a(HudStyle.INK, a), 7f);
                    }
                    waveform(ctx, cw - 6f, ch / 2f, 8f, a);
                }
                case NOTIFICATION -> notification(ctx, cw, ch / 2f, a);
                case EXPANDED -> {
                    card(ctx, cw, ch, a);
                    if (v > 0.5f) hitBoxes(mid, y + pillH / 2f, k, cw, ch);
                }
            }
            pose.popMatrix();
        }
    }

    /** The second island: it buds off the right edge, stretching a neck until it snaps. */
    private void bubble(GuiGraphicsExtractor ctx, float edge, float y, float out, float alpha) {
        float d = PILL_H;
        float bx = edge - d + out * (d + BUBBLE_GAP);
        float gap = bx - edge;
        if (gap > -2f && gap < 3f) {
            float thin = Math.max(0f, gap) / 3f;
            float from = edge - 6f, span = bx + 6f - from;
            for (float sx = from; sx < from + span; sx += 0.5f) {
                float waist = (float) Math.sin(Math.PI * (sx - from) / span);
                float half = d / 2f * (1f - waist * (0.25f + 0.7f * thin));
                RenderUtils.rounded(ctx, sx, y + d / 2f - half, 0.8f, half * 2f, 0f, HudStyle.a(HudStyle.glass() || com.ghostvisuals.client.gui.Theme.isBlur() ? HudStyle.PANEL
                        : com.ghostvisuals.client.gui.Glass.solidFill(), alpha * (HudStyle.glass() ? .35f : 1f)));
            }
        }
        HudStyle.surface(ctx, bx, y, d, d, d / 2f, HudStyle.PANEL, alpha * Math.min(1f, out));
        cover(ctx, bx + 2.5f, y + 2.5f, 11f, 5.5f, alpha * Math.min(1f, out));
    }

    private int lastCombatSecond = Integer.MIN_VALUE;
    private String combatLabel = "PvP";
    private float combatShown, combatPulse;

    private void updateCombatView() {
        float left = Combat.secondsLeft();
        int seconds = (int) Math.ceil(left);
        if (seconds != lastCombatSecond) {
            combatLabel = left < 0 ? "PvP" : seconds >= 60 ? clock(seconds) : seconds + "s";
            lastCombatSecond = seconds;
        }
        combatPulse = left > 0 && left <= 3 ? .5f + .5f * (float) Math.cos(left * Math.PI * 2) : 0f;
    }

    /** Swords and the countdown in a tile of their own. */
    private void combat(GuiGraphicsExtractor ctx, float x, float y, float a) {
        int red = HudStyle.RED;
        float tw = HudStyle.width(Msdf.Face.MEDIUM, combatLabel, 7.5f);
        float cw = 22f + Math.max(13f, tw), cy = y + PILL_H / 2f;
        RenderUtils.shadow(ctx, x, y, cw, PILL_H, PILL_H / 2f, 6, 0x000000, 0.22f * a);
        HudStyle.surface(ctx, x, y, cw, PILL_H, PILL_H / 2f, HudStyle.PANEL, a);
        RenderUtils.rounded(ctx, x + 2f, y + 2f, cw - 4f, PILL_H - 4f, 6f,
                HudStyle.a(red, a * (.14f + .12f * combatPulse)));
        RenderUtils.lucide(ctx, Msdf.SWORDS, x + 9f, cy, 8f + combatPulse, HudStyle.a(red, a));
        HudStyle.text(ctx, Msdf.Face.MEDIUM, combatLabel, x + 16f + (cw - 20f - tw) / 2f, cy, HudStyle.a(red, a), 7.5f);
    }

    /** A small icon with the time running out around it, the name, and a switch or a short remark. */
    private void notification(GuiGraphicsExtractor ctx, float cw, float cy, float a) {
        if (note == null) return;
        int color = NoteArt.color(note);
        float r = NOTE_H / 2f;
        // light from the icon, a soft flash when something changed
        float flash = 1f - NoteArt.ease(note.elapsedMs() / 500f);
        Sdf.drawH(ctx, 0f, cy - r, cw, NOTE_H, r, HudStyle.a(color, a * (.1f + .12f * flash)), HudStyle.a(color, a * .08f * flash));
        NoteArt.ring(ctx, r, cy, 5.8f, .9f, 1f - note.progress(), color, a);
        NoteArt.icon(ctx, note, r, cy, 6.6f, color, a);

        // the text of the next note rolls in from below
        float roll = NoteArt.ease(note.elapsedMs() / 260f), ta = a * (.25f + .75f * roll), ty = cy + 2f * (1f - roll);
        HudStyle.text(ctx, Msdf.Face.MEDIUM, noteTitle, NOTE_TEXT, ty, HudStyle.a(HudStyle.INK, ta), 7f);

        float end = cw - 6f;
        if (note.kind() == Notifications.Kind.MODULE) NoteArt.toggle(ctx, end - NOTE_SWITCH, cy, NOTE_SWITCH, 8f, NoteArt.flip(note), a);
        else HudStyle.text(ctx, Msdf.Face.MEDIUM, noteTail, end - 1.5f - HudStyle.width(Msdf.Face.MEDIUM, noteTail, 6.5f), ty,
                HudStyle.a(color, ta), 6.5f);
    }

    private void fitNote() {
        // client info is a sentence of its own, there the name in front would only take the room
        boolean info = note.kind() == Notifications.Kind.INFO;
        noteTitle = RenderUtils.clip(Minecraft.getInstance().font, info ? note.sub() : note.title(), info ? 150f : 90f, HudStyle.s(7f));
        noteTail = switch (note.kind()) {
            case MODULE, INFO -> "";
            case BLOCKED -> Lang.t("Safe mode");
            case DURABILITY -> NoteArt.percent(note);
        };
        float tail = note.kind() == Notifications.Kind.MODULE ? NOTE_SWITCH : 1.5f + HudStyle.width(Msdf.Face.MEDIUM, noteTail, 6.5f);
        // never narrower than the resting pill, so it does not shrink for a short name
        notifW = Math.max(baseWidth(Mode.IDLE), NOTE_TEXT + HudStyle.width(Msdf.Face.MEDIUM, noteTitle, 7f) + 6f + tail + 6f);
    }

    private void card(GuiGraphicsExtractor ctx, float cw, float ch, float a) {
        MediaBridge media = MediaBridge.get();
        boolean session = media.hasSession();

        cover(ctx, 9f, 8f, 24f, 6f, a);
        float tx = CARD_LEFT, maxW = cw - CARD_SIDES;
        if (lyricsMode.getIndex() == LYRICS_TITLE && ticker.has()) ticker.draw(ctx, tx, 15f, maxW, 7.5f, false, a);
        else HudStyle.text(ctx, Msdf.Face.MEDIUM, cardTitle, tx, 15f,
                HudStyle.a(HudStyle.INK, a), 7.5f);
        HudStyle.text(ctx, Msdf.Face.REGULAR, cardArtist, tx, 25f,
                HudStyle.a(HudStyle.MUTED, a), 6.5f);
        waveform(ctx, cw - 11f, 20f, 12f, a);

        float duration = session ? media.duration() : 0f;
        if (duration > 0f) {
            float position = media.position();
            String done = clock(position), rest = "-" + clock(duration - position);
            float restW = HudStyle.width(Msdf.Face.MEDIUM, rest, 5.5f);
            HudStyle.text(ctx, Msdf.Face.MEDIUM, done, 9f, 40f, HudStyle.a(HudStyle.MUTED, a), 5.5f);
            HudStyle.text(ctx, Msdf.Face.MEDIUM, rest, cw - 9f - restW, 40f, HudStyle.a(HudStyle.MUTED, a), 5.5f);
            float barX = 29f, barW = cw - 58f;
            RenderUtils.rounded(ctx, barX, 38.75f, barW, 2.5f, 1.25f, HudStyle.a(0x40FFFFFF, a));
            RenderUtils.rounded(ctx, barX, 38.75f, Math.max(2.5f, barW * position / duration), 2.5f, 1.25f,
                    HudStyle.a(HudStyle.INK, a));
        }

        float by = ch - 11f, mid = cw / 2f;
        int ink = HudStyle.a(HudStyle.INK, a);
        RenderUtils.lucide(ctx, Msdf.PREVIOUS, mid - 26f, by, 9f, ink);
        RenderUtils.lucide(ctx, media.isPlaying() ? Msdf.PAUSE : Msdf.PLAY, mid, by, 11f, ink);
        RenderUtils.lucide(ctx, Msdf.NEXT, mid + 26f, by, 9f, ink);
    }

    private static String clock(float seconds) {
        int s = Math.max(0, (int) seconds);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    private void hitBoxes(float midX, float midY, float k, float cw, float ch) {
        float by = midY + (ch / 2f - 11f) * k;
        float size = 18f * k;
        set(prevBox, midX - 26f * k - size / 2f, by - size / 2f, size, size);
        set(playBox, midX - size / 2f, by - size / 2f, size, size);
        set(nextBox, midX + 26f * k - size / 2f, by - size / 2f, size, size);
        controlsShown = true;
    }

    /** Stores a hit box in screen space (the island may be drawn scaled around its top-left). */
    private void set(float[] box, float x, float y, float w, float h) {
        box[0] = dx + (x - dx) * scale;
        box[1] = dy + (y - dy) * scale;
        box[2] = w * scale;
        box[3] = h * scale;
    }

    /** Handles a click on the transport buttons; coordinates are GUI-scaled screen pixels. */
    public boolean click(float mx, float my) {
        if (!controlsShown) return false;
        MediaBridge media = MediaBridge.get();
        if (inside(prevBox, mx, my)) {
            media.previous();
            return true;
        }
        if (inside(playBox, mx, my)) {
            media.toggle();
            return true;
        }
        if (inside(nextBox, mx, my)) {
            media.next();
            return true;
        }
        return false;
    }

    private static boolean inside(float[] b, float mx, float my) {
        return mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3];
    }
}
