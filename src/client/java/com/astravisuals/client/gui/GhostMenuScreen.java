package com.astravisuals.client.gui;

import com.astravisuals.client.Version;
import com.astravisuals.client.hud.Lyrics;
import com.astravisuals.client.hud.MediaBridge;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.astravisuals.client.module.modules.visuals.MainMenu;
import com.mojang.realmsclient.RealmsMainScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The Ghost title screen: large type on the left, one glass pill that glides between entries. */
public class GhostMenuScreen extends Screen {
    private static final DateTimeFormatter MENU_CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_PL = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl-PL"));
    private static final DateTimeFormatter DATE_EN = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);

    /** Set by "classic menu": the vanilla title screen stays until a world is entered or the game restarts. */
    private static boolean classic;

    private static final float ITEM = 27f;
    private static final float LEFT = 34f;
    private static final float TEXT = 1.25f;
    private static final float NAV = 166f;

    private int symbol(int index) {
        if (index == entries.size()-1) return Msdf.CROSS;
        if (index == entries.size()-2) return Msdf.GAUGE;
        return switch (index) {
            case 0 -> Msdf.FOLDER;
            case 1 -> Msdf.GLOBE;
            case 2 -> Msdf.SPARKLES;
            default -> Msdf.PANEL;
        };
    }

    private record Entry(String label, boolean active, Runnable action) {}

    private final List<Entry> entries = new ArrayList<>();
    private final float[] shift = new float[8];
    private float pillY = -1f, pillW, pillAlpha;
    private int keyboard = -1;
    private int lastMouseX = -1, lastMouseY = -1;
    private boolean polish;
    private long last = System.nanoTime();
    private final long opened = System.nanoTime();
    private float scale = 1f, vw, vh;
    private final PlanetPoke planet = new PlanetPoke();
    private String lyricLine = "", lyricBefore = "";
    private long lyricSince;
    private float lyricShown;

    public GhostMenuScreen() {
        super(Component.literal("GhostVisuals"));
    }

    private static MainMenu module() {
        for (Module m : ModuleManager.getInstance().getModules()) {
            if (m instanceof MainMenu menu) return menu;
        }
        return null;
    }

    static boolean wanted() {
        MainMenu menu = module();
        return !classic && menu != null && menu.isEnabled() && !Minecraft.getInstance().isDemo();
    }

    /** Called for every screen change. */
    public static Screen swap(Screen screen) {
        if (screen == null || !wanted()) return screen;
        if (screen.getClass() == TitleScreen.class) return new GhostMenuScreen();
        // the game's own server list: after leaving a server, or past the safety warning
        if (screen.getClass() == JoinMultiplayerScreen.class) return new GhostServersScreen(new GhostMenuScreen());
        return screen;
    }

    /** Catches the title screen that the game opens by itself. */
    public static void tick(Minecraft mc) {
        if (mc.level != null) {
            classic = false;
            return;
        }
        Screen current = mc.gui.screen();
        if (current != null && current.getClass() == TitleScreen.class && wanted()) {
            mc.setScreenAndShow(new GhostMenuScreen());
        }
    }

    private static final float BACK_X = 8f, BACK_Y = 5f, BACK_H = 20f;

    private static boolean offersReturn(Screen screen) {
        MainMenu menu = module();
        return classic && menu != null && menu.isEnabled() && screen.getClass() == TitleScreen.class
                && !Minecraft.getInstance().isDemo();
    }

    private static String returnLabel() {
        return Minecraft.getInstance().options.languageCode.startsWith("pl") ? "Menu GhostVisuals" : "GhostVisuals menu";
    }

    private static float returnWidth() {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, returnLabel()) * .8f + 35f;
    }

    /** A button in the corner of the classic title screen that brings this menu back. */
    public static void registerReturnButton() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                // long disconnect reasons scroll on the Ghost version of that screen
                ScreenMouseEvents.afterMouseScroll(screen).register((s, x, y, sx, sy, used) -> {
                    GhostSkin.scroll(s, sy);
                    return used;
                });
            }
            if (screen.getClass() != TitleScreen.class) return;
            ScreenEvents.afterExtract(screen).register((s, ctx, mx, my, delta) -> {
                if (!offersReturn(s)) return;
                float width = returnWidth();
                boolean over = inside(mx, my, BACK_X, BACK_Y, width, BACK_H);
                RenderUtils.rounded(ctx, BACK_X, BACK_Y, width, BACK_H, BACK_H / 2f,
                        Theme.withAlpha(0x101116, over ? .88f : .66f));
                RenderUtils.border(ctx, BACK_X, BACK_Y, width, BACK_H, BACK_H / 2f,
                        Theme.withAlpha(0xFFFFFF, over ? .34f : .14f));
                ctx.pose().pushMatrix();
                ctx.pose().translate(BACK_X + 14, BACK_Y + BACK_H / 2f);
                ctx.pose().scale(.6f, .6f);
                AstraMark.draw(ctx, 0, 1, 1, Theme.accent(), 1f,
                        Theme.guiAnimations());
                ctx.pose().popMatrix();
                RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, returnLabel(), BACK_X + 26, BACK_Y + BACK_H / 2f,
                        white(over ? 1f : .86f), .8f);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (event.button() != 0 || !offersReturn(s)
                        || !inside(event.x(), event.y(), BACK_X, BACK_Y, returnWidth(), BACK_H)) return true;
                click();
                classic = false;
                client.setScreenAndShow(new GhostMenuScreen());
                return false;
            });
        });
    }

    private String tr(String pl, String en) {
        return polish ? pl : en;
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        polish = mc.options.languageCode.startsWith("pl");
        MediaBridge.get().start();
        boolean multi = mc.allowsMultiplayer();
        entries.clear();
        entries.add(new Entry(tr("Jeden gracz", "Singleplayer"), true,
                () -> mc.setScreenAndShow(new GhostWorldsScreen(this))));
        entries.add(new Entry(tr("Wielu graczy", "Multiplayer"), multi, () -> mc.setScreenAndShow(
                mc.options.skipMultiplayerWarning ? new GhostServersScreen(this) : new SafetyScreen(this))));
        entries.add(new Entry("Realms", multi, () -> mc.setScreenAndShow(new RealmsMainScreen(this))));
        Screen mods = modsScreen();
        if (mods != null) entries.add(new Entry(tr("Mody", "Mods"), true, () -> mc.setScreenAndShow(modsScreen())));
        entries.add(new Entry(tr("Opcje", "Options"), true,
                () -> mc.setScreenAndShow(new OptionsScreen(this, mc.options, false))));
        entries.add(new Entry(tr("Wyjdź z gry", "Quit game"), true, mc::stop));
    }

    /** Mod Menu's list, when that mod is installed. */
    private Screen modsScreen() {
        try {
            return (Screen) Class.forName("com.terraformersmc.modmenu.gui.ModsScreen")
                    .getConstructor(Screen.class).newInstance(this);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void layout() {
        scale = Math.min(1f, Math.min(height / 300f, width / 520f));
        vw = width / scale;
        vh = height / scale;
    }

    private float listTop() {
        return vh * .5f - entries.size() * ITEM / 2f + 8f;
    }

    private float labelWidth(Entry e) {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, e.label()) * TEXT;
    }

    private int entryAt(double mx, double my) {
        float top = listTop();
        for (int i = 0; i < entries.size(); i++) {
            float y = top + i * ITEM;
            if (my >= y && my < y + ITEM && mx >= LEFT - 14 && mx < LEFT - 13 + NAV) {
                return i;
            }
        }
        return -1;
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        MainMenu menu = module();
        MenuBackground.draw(ctx, width, height, menu == null ? 0 : menu.background().getIndex(), planet);
        // soft shade behind the words
        for (int i = 0; i < 40; i++) {
            int x0 = Math.round(width * .55f * i / 40f), x1 = Math.round(width * .55f * (i + 1) / 40f);
            float f = 1f - i / 40f;
            ctx.fill(x0, 0, x1, height, Math.round(105f * f * f) << 24);
        }
        // everything from here on sits above the copy that the glass looks through
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    private void glass(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, float alpha) {
        if (Theme.background() == 0) {
            Glass.solid(ctx, x, y, w, h, radius, alpha);
        } else if (Theme.isBlur()) {
            Glass.frost(ctx, x, y, w, h, radius, alpha, .42f);
        } else if (GlassBackdrop.ready()) {
            float bevel = Math.clamp(Math.min(w, h) * .34f, .5f, 16f);
            Glass.menu(ctx, x, y, w, h, radius, Glass.tint(.20f), alpha, 14f, bevel, 0f);
            RenderUtils.border(ctx, x, y, w, h, radius, Theme.withAlpha(0xFFFFFF, .10f * alpha));
        } else {
            RenderUtils.rounded(ctx, x, y, w, h, radius, Theme.withAlpha(0x101116, .62f * alpha));
        }
    }

    private static int white(float alpha) {
        return Theme.withAlpha(0xFFFFFF, alpha);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        layout();
        long now = System.nanoTime();
        float dt = Math.min(.1f, (now - last) / 1e9f);
        last = now;
        boolean animate = Theme.guiAnimations();
        float ease = animate ? 1f - (float) Math.exp(-dt * 16f) : 1f;
        float intro = animate ? Math.min(1f, (now - opened) / 5e8f) : 1f;
        intro = 1f - (1f - intro) * (1f - intro) * (1f - intro);
        double mx = mouseX / scale, my = mouseY / scale;
        if (mouseX != lastMouseX || mouseY != lastMouseY) {
            if (lastMouseX >= 0) keyboard = -1;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
        }

        if (planetShown()) {
            planet.update(mouseX, mouseY, width, height, animate ? dt : 0f);
        }

        ctx.pose().pushMatrix();
        ctx.pose().scale(scale, scale);

        AstraMark.draw(ctx, LEFT + 6, 30, 1, Theme.accent(), intro, animate);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, "GhostVisuals", LEFT + 23, 30, white(intro), 1.2f);

        float top = listTop();
        int hover = keyboard >= 0 ? keyboard : entryAt(mx, my);
        if (hover >= 0 && entries.get(hover).active()) {
            float ty = top + hover * ITEM + 1.5f;
            float tw = NAV;
            if (pillY < 0 || pillAlpha < .02f) {
                pillY = ty;
                pillW = tw;
            }
            pillY += (ty - pillY) * ease;
            pillW += (tw - pillW) * ease;
            pillAlpha += (1f - pillAlpha) * ease;
        } else {
            pillAlpha -= pillAlpha * ease;
        }
        float panelH = ITEM * entries.size() + 14;
        glass(ctx, LEFT-20, top-7, NAV+14, panelH, 19, intro);
        RenderUtils.rounded(ctx, LEFT-20, top-7, NAV+14, panelH, 19, Theme.withAlpha(0x090B16,.24f*intro));
        if (pillAlpha > .02f) {
            RenderUtils.rounded(ctx, LEFT-13, pillY, pillW, ITEM-3, 12, Theme.accent(.18f*pillAlpha));
            RenderUtils.border(ctx, LEFT-13, pillY, pillW, ITEM-3, 12, Theme.accent(.52f*pillAlpha));
        }

        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            float in = Math.clamp(intro * 1.8f - i * .12f, 0f, 1f);
            shift[i] += ((i == hover && e.active() ? 4f : 0f) - shift[i]) * ease;
            float alpha = !e.active() ? .28f : i == hover ? 1f : .74f;
            float center = top + i*ITEM + ITEM/2;
            RenderUtils.lucide(ctx, symbol(i), LEFT+2, center, 12f,
                    i == entries.size()-1 ? Theme.withAlpha(0xFF999E,alpha*in) : white(alpha*in));
            if (shift[i] > .1f) RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "?",
                    LEFT+NAV-26+shift[i], center, white(in*shift[i]*.25f), 1.18f);
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, e.label(), LEFT + 16 + shift[i] - (1f - in) * 8f,
                    top + i * ITEM + ITEM / 2f, white(alpha * in), TEXT);
        }

        clock(ctx, intro);
        switcher(ctx, mx, my, intro);
        player(ctx, mx, my, intro);
        lyrics(ctx, intro, ease);

        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, "GhostVisuals " + Version.get() + "  ·  Minecraft "
                + SharedConstants.getCurrentVersion().name(), vw - 20, vh - 21, white(.45f * intro), .72f);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, "Copyright Mojang AB. Do not distribute!",
                vw - 20, vh - 11, white(.32f * intro), .66f);

        ctx.pose().popMatrix();
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private void clock(GuiGraphicsExtractor ctx, float intro) {
        LocalDateTime time = LocalDateTime.now();

        float right = vw - 30;
        glass(ctx, right-124, 12, 137, 72, 17, intro);
        RenderUtils.rounded(ctx,right-124,12,137,72,17,Theme.withAlpha(0x090B16,.24f*intro));
        RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, time.format(MENU_CLOCK), right, 36,
                white(.96f * intro), 3f);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, time.format(polish ? DATE_PL : DATE_EN),
                right, 59, white(.66f * intro), .9f);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, Minecraft.getInstance().getUser().getName(), right, 72,
                white(.45f * intro), .82f);
    }

    private String backgroundName(int i) {
        if (i == 0) return "Auto";
        if (i == 1) return tr("Kolor motywu", "Accent color");
        return MainMenu.BACKGROUNDS[i];
    }

    private void switcher(GuiGraphicsExtractor ctx, double mx, double my, float intro) {
        MainMenu menu = module();
        if (menu == null) return;
        float x = LEFT - 13, y = vh - 34, w = 150, h = 21;
        glass(ctx, x, y, w, h, h / 2f, intro);
        boolean over = inside(mx, my, x, y, w, h);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "‹", x + 12, y + h / 2f - .5f,
                white((over && mx < x + w / 2f ? 1f : .5f) * intro), 1.2f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "›", x + w - 12, y + h / 2f - .5f,
                white((over && mx >= x + w / 2f ? 1f : .5f) * intro), 1.2f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, tr("Tło: ", "Background: ")
                + backgroundName(menu.background().getIndex()), x + w / 2f, y + h / 2f, white(.9f * intro), .82f);
        boolean overClassic = inside(mx, my, x + w + 8, y, classicWidth(), h);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, classicLabel(), x + w + 12, y + h / 2f,
                white((overClassic ? .95f : .42f) * intro), .76f);
    }

    private String classicLabel() {
        return tr("Zwykłe menu", "Classic menu");
    }

    private float classicWidth() {
        return RenderUtils.stringWidth(Msdf.Face.REGULAR, classicLabel()) * .76f + 8f;
    }

    private static final float CARD_W = 196f, CARD_H = 66f;

    private void player(GuiGraphicsExtractor ctx, double mx, double my, float intro) {
        MediaBridge media = MediaBridge.get();
        if (!media.hasSession()) return;
        float x = vw - CARD_W - 20, y = vh - CARD_H - 32;
        glass(ctx, x, y, CARD_W, CARD_H, 16f, intro);
        Identifier cover = media.thumbnail();
        if (cover != null) {
            ImgSdf.draw(ctx, cover, x + 9, y + 9, 42, 42, 9f, white(intro));
        } else {
            RenderUtils.rounded(ctx, x + 9, y + 9, 42, 42, 9f, white(.10f * intro));
            RenderUtils.lucide(ctx, Msdf.MUSIC, x + 30, y + 30, 18, white(.7f * intro));
        }
        float tx = x + 60, room = CARD_W - 70;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, fit(media.title(), room, .9f), tx, y + 16, white(intro), .9f);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, fit(media.artist(), room, .76f), tx, y + 28,
                white(.62f * intro), .76f);
        int[] icons = {Msdf.PREVIOUS, media.isPlaying() ? Msdf.PAUSE : Msdf.PLAY, Msdf.NEXT};
        for (int i = 0; i < 3; i++) {
            float cx = tx + 9 + i * 28;
            boolean over = inside(mx, my, cx - 10, y + 34, 20, 18);
            RenderUtils.lucide(ctx, icons[i], cx, y + 43, i == 1 ? 13 : 11, white((over ? 1f : .66f) * intro));
        }
        double duration = media.duration();
        float part = duration > 0 ? (float) Math.clamp(media.position() / duration, 0.0, 1.0) : 0f;
        RenderUtils.rounded(ctx, x + 10, y + CARD_H - 9, CARD_W - 20, 2.4f, 1.2f, white(.16f * intro));
        if (part > 0.01f) {
            RenderUtils.rounded(ctx, x + 10, y + CARD_H - 9, (CARD_W - 20) * part, 2.4f, 1.2f, white(.85f * intro));
        }
    }

    /** The line being sung, in a glass pill at the top, with the current word lit. */
    private void lyrics(GuiGraphicsExtractor ctx, float intro, float ease) {
        MediaBridge media = MediaBridge.get();
        Lyrics lyrics = Lyrics.get();
        Lyrics.Highlight cue = null;
        Lyrics.Verse verse = null;
        if (media.hasSession()) {
            lyrics.enabled = true;
            verse = lyrics.verse(media.title(), media.artist(), media.position(), media.duration());
            if (verse != null) {
                cue = lyrics.highlight(media.title(), media.artist(), media.position(), media.duration());
            }
        }
        lyricShown += ((cue != null ? 1f : 0f) - lyricShown) * ease;
        if (cue == null) {
            if (lyricShown < .02f) lyricLine = "";
            return;
        }
        if (!cue.text().equals(lyricLine)) {
            lyricBefore = lyricLine;
            lyricLine = cue.text();
            lyricSince = System.nanoTime();
        }
        float change = Theme.guiAnimations() ? Math.min(1f, (System.nanoTime() - lyricSince) / 2.8e8f) : 1f;
        change = 1f - (1f - change) * (1f - change);

        // bare lettering across the top, between the logo and the clock
        float room = Math.min(360f, vw - 300f);
        float full = RenderUtils.stringWidth(Msdf.Face.MEDIUM, lyricLine);
        float size = Math.clamp(room / Math.max(1f, full), 1f, 1.5f);
        List<String> rows = new ArrayList<>();
        if (full * size <= room) {
            rows.add(lyricLine);
        } else {
            StringBuilder row = new StringBuilder();
            for (String word : lyricLine.split(" ")) {
                String longer = row.isEmpty() ? word : row + " " + word;
                if (!row.isEmpty() && RenderUtils.stringWidth(Msdf.Face.MEDIUM, longer) * size > room) {
                    rows.add(row.toString());
                    row = new StringBuilder(word);
                } else {
                    row = new StringBuilder(longer);
                }
            }
            rows.add(row.toString());
        }
        String next = verse.next().isBlank() ? "" : fit(verse.next(), room, .85f);
        float alpha = lyricShown * intro;
        float line = 12f * size + 2f;

        int offset = 0;
        float cy = 30f + (1f - change) * 4f;
        for (String row : rows) {
            int at = lyricLine.indexOf(row, offset);
            if (at < 0) at = offset;
            int end = at + row.length();
            offset = end;
            int from = Math.clamp(cue.start() - at, 0, row.length()), to = Math.clamp(cue.end() - at, 0, row.length());
            // no word lit: the whole line is either still coming or already sung
            boolean unlit = cue.end() <= cue.start();
            String sung = unlit ? row : row.substring(0, from), now = unlit ? "" : row.substring(from, to);
            String coming = unlit ? "" : row.substring(to);
            if (!unlit && cue.end() <= at) {
                sung = "";
                now = "";
                coming = row;
            } else if (!unlit && cue.start() >= end) {
                sung = row;
                now = "";
                coming = "";
            }
            float tx = vw / 2f - RenderUtils.stringWidth(Msdf.Face.MEDIUM, row) * size / 2f;
            tx = word(ctx, sung, tx, cy, white(.95f * alpha * change), size);
            tx = word(ctx, now, tx, cy, Theme.withAlpha(Theme.isMono() ? 0xFFFFFF : Theme.accent(), alpha * change), size);
            word(ctx, coming, tx, cy, white((unlit ? .95f : .5f) * alpha * change), size);
            cy += line;
        }
        if (!next.isEmpty()) {
            float ny = cy - line + 6f * size + 8f;
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, next, vw / 2f + .6f, ny + .8f,
                    Theme.withAlpha(0x000000, .45f * alpha), .85f);
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, next, vw / 2f, ny, white(.55f * alpha), .85f);
        }
    }

    private static float word(GuiGraphicsExtractor ctx, String text, float x, float y, int color, float size) {
        if (text.isEmpty()) return x;
        // a soft shadow instead of a card, so bare lyrics stay readable over any background
        int shade = (color >>> 24) / 2 << 24;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, text, x + .6f, y + .8f, shade, size);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, text, x, y, color, size);
        return x + RenderUtils.stringWidth(Msdf.Face.MEDIUM, text) * size;
    }

    private boolean planetShown() {
        MainMenu menu = module();
        return menu != null && MenuBackground.hasPlanet(menu.background().getIndex());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        planet.release();
        return super.mouseReleased(event);
    }

    private static String fit(String text, float room, float size) {
        if (text == null) return "";
        if (RenderUtils.stringWidth(Msdf.Face.MEDIUM, text) * size <= room) return text;
        int n = text.length();
        while (n > 1 && RenderUtils.stringWidth(Msdf.Face.MEDIUM, text.substring(0, n) + "...") * size > room) n--;
        return text.substring(0, n).stripTrailing() + "...";
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    private void run(int i) {
        if (i < 0 || i >= entries.size() || !entries.get(i).active()) return;
        click();
        entries.get(i).action().run();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (event.button() != 0) return super.mouseClicked(event, consumed);
        layout();
        double mx = event.x() / scale, my = event.y() / scale;
        int entry = entryAt(mx, my);
        if (entry >= 0) {
            run(entry);
            return true;
        }
        MainMenu menu = module();
        float x = LEFT - 13, y = vh - 34;
        if (menu != null && inside(mx, my, x, y, 150, 21)) {
            menu.background().cycle(mx < x + 75 ? -1 : 1);
            click();
            return true;
        }
        if (inside(mx, my, x + 158, y, classicWidth(), 21)) {
            click();
            classic = true;
            Minecraft.getInstance().setScreenAndShow(new TitleScreen());
            return true;
        }
        MediaBridge media = MediaBridge.get();
        if (media.hasSession()) {
            float px = vw - CARD_W - 20 + 69, py = vh - CARD_H - 32 + 34;
            for (int i = 0; i < 3; i++) {
                if (!inside(mx, my, px + i * 28 - 10, py, 20, 18)) continue;
                if (i == 0) media.previous();
                else if (i == 1) media.toggle();
                else media.next();
                click();
                return true;
            }
        }
        if (planetShown() && planet.over(event.x(), event.y(), width, height)) {
            planet.press(event.x(), event.y(), width, height);
            click();
            return true;
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_TAB) {
            int step = key == GLFW.GLFW_KEY_UP ? -1 : 1;
            int i = keyboard;
            do {
                i = Math.floorMod(i < 0 && step < 0 ? entries.size() - 1 : i + step, entries.size());
            } while (!entries.get(i).active());
            keyboard = i;
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && keyboard >= 0) {
            run(keyboard);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
