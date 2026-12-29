package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Version;
import com.ghostvisuals.client.hud.Lyrics;
import com.ghostvisuals.client.hud.MediaBridge;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.mojang.realmsclient.RealmsMainScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The Ghost title screen: large type on the left, one glass pill that glides between entries. */
public class GhostMenuScreen extends Screen {
    private static final DateTimeFormatter MENU_CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_PL = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl-PL"));
    private static final DateTimeFormatter DATE_EN = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);

    /** Set by "classic menu": the vanilla title screen stays until a world is entered or the game restarts. */
    private static boolean classic;

    private static final float ITEM = 27f;
    static final float LEFT = 34f;
    private static final float TEXT = 1.55f;

    record Entry(String label, boolean active, Runnable action) {}

    final List<Entry> entries = new ArrayList<>();
    private final float[] shift = new float[8];
    private float pillY = -1f, pillW, pillAlpha;
    private int keyboard = -1;
    private int lastMouseX = -1, lastMouseY = -1;
    boolean polish;
    private long last = System.nanoTime();
    private final long opened = System.nanoTime();
    float scale = 1f, vw, vh;
    private String lyricLine = "", lyricBefore = "";
    private long lyricSince;
    private float lyricShown;

    public GhostMenuScreen() {
        this("GhostVisuals");
    }

    GhostMenuScreen(String title) {
        super(Component.literal(title));
    }

    static boolean wanted() {
        return !classic && MenuOptions.enabled() && !Minecraft.getInstance().isDemo();
    }

    /** Called for every screen change. */
    public static Screen swap(Screen screen) {
        if (screen == null) return null;
        if (screen.getClass() == PauseScreen.class) return GhostPauseScreen.swap((PauseScreen) screen);
        if (!wanted()) return screen;
        if (screen.getClass() == TitleScreen.class) return new GhostMenuScreen();
        // the game's own server list: after leaving a server, or past the safety warning
        if (screen.getClass() == JoinMultiplayerScreen.class) return new GhostServersScreen(new GhostMenuScreen());
        return screen;
    }

    /** Catches the title screen that the game opens by itself. */
    public static void tick(Minecraft mc) {
        GhostSkin.tidy(mc);
        if (mc.level != null) {
            classic = false;
            return;
        }
        Screen current = mc.gui.screen();
        if (current != null && current.getClass() == TitleScreen.class && wanted()) {
            mc.gui.setScreen(new GhostMenuScreen());
        }
    }

    private static final float BACK_X = 8f, BACK_Y = 5f, BACK_H = 20f;

    private static boolean offersReturn(Screen screen) {
        if (screen instanceof PauseScreen pause) return MenuStore.classicPause() && GhostPauseScreen.possible(pause);
        return classic && MenuOptions.enabled() && screen.getClass() == TitleScreen.class
                && !Minecraft.getInstance().isDemo();
    }

    private static String returnLabel() {
        return com.ghostvisuals.client.Lang.polish() ? "Menu GhostVisuals" : "GhostVisuals menu";
    }

    private static float returnWidth() {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, returnLabel()) * .8f + 35f;
    }

    /** A button in the corner of the classic title screen and pause menu that brings this menu back. */
    public static void registerReturnButton() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                GhostSkin.offerReconnect(screen);
                // long disconnect reasons scroll on the Ghost version of that screen
                ScreenMouseEvents.afterMouseScroll(screen).register((s, x, y, sx, sy, used) -> {
                    GhostSkin.scroll(s, sy);
                    return used;
                });
            }
            if (screen.getClass() != TitleScreen.class && screen.getClass() != PauseScreen.class) return;
            ScreenEvents.afterExtract(screen).register((s, ctx, mx, my, delta) -> {
                if (!offersReturn(s)) return;
                float width = returnWidth();
                boolean over = inside(mx, my, BACK_X, BACK_Y, width, BACK_H);
                if (Theme.background() == 0) {
                    Glass.solidCard(ctx, BACK_X, BACK_Y, width, BACK_H, BACK_H / 2f, over ? 1f : 0f, 0f, 1f);
                } else {
                    RenderUtils.rounded(ctx, BACK_X, BACK_Y, width, BACK_H, BACK_H / 2f,
                            Theme.withAlpha(0x101116, over ? .88f : .66f));
                    RenderUtils.border(ctx, BACK_X, BACK_Y, width, BACK_H, BACK_H / 2f,
                            Theme.withAlpha(0xFFFFFF, over ? .34f : .14f));
                }
                ctx.pose().pushMatrix();
                ctx.pose().translate(BACK_X + 14, BACK_Y + BACK_H / 2f);
                ctx.pose().scale(.6f, .6f);
                GhostMark.draw(ctx, 0, 1, 1, Theme.accent(), 1f,
                        Theme.guiAnimations());
                ctx.pose().popMatrix();
                RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, returnLabel(), BACK_X + 26, BACK_Y + BACK_H / 2f,
                        white(over ? 1f : .86f), .8f);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (event.button() != 0 || !offersReturn(s)
                        || !inside(event.x(), event.y(), BACK_X, BACK_Y, returnWidth(), BACK_H)) return true;
                click();
                if (s instanceof PauseScreen pause) {
                    MenuStore.classicPause(false);
                    client.gui.setScreen(new GhostPauseScreen(pause));
                } else {
                    classic = false;
                    client.gui.setScreen(new GhostMenuScreen());
                }
                return false;
            });
        });
    }

    String tr(String pl, String en) {
        return polish ? pl : en;
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        polish = com.ghostvisuals.client.Lang.polish();
        MediaBridge.get().start();
        boolean multi = mc.allowsMultiplayer();
        picker = false;
        resume();
        entries.clear();
        entries.add(new Entry(tr("Jeden gracz", "Singleplayer"), true,
                () -> mc.gui.setScreen(new GhostWorldsScreen(this))));
        entries.add(new Entry(tr("Wielu graczy", "Multiplayer"), multi, () -> mc.gui.setScreen(
                mc.options.skipMultiplayerWarning ? new GhostServersScreen(this) : new SafetyScreen(this))));
        entries.add(new Entry("Realms", multi, () -> mc.gui.setScreen(new RealmsMainScreen(this))));
        Screen mods = modsScreen();
        if (mods != null) entries.add(new Entry(tr("Mody", "Mods"), true, () -> mc.gui.setScreen(modsScreen())));
        entries.add(new Entry(tr("Opcje", "Options"), true,
                () -> mc.gui.setScreen(new OptionsScreen(this, mc.options, false))));
        entries.add(new Entry(tr("Wyjdź z gry", "Quit game"), true, mc::stop));
    }

    // ---- pick up where you left off

    /** The last server and the last world, newest first. */
    private record Resume(String key, String name, long at, Runnable open) {}

    private static final float RESUME_ROW = 31f;

    private ServerPings.Probe probe;
    private ServerData lastServer;
    private CompletableFuture<List<LevelSummary>> worlds;
    private final Map<String, FaviconTexture> icons = new HashMap<>();
    private final float[] warm = new float[2];
    private float resumeY = -1f, resumeIn;

    private void resume() {
        Minecraft mc = Minecraft.getInstance();
        String address = MenuStore.lastAddress();
        if (probe == null && !address.isBlank() && mc.allowsMultiplayer()) {
            ServerList list = new ServerList(mc);
            list.load();
            lastServer = list.get(address);
            if (lastServer == null) {
                String unnamed = Component.translatable("selectServer.defaultName").getString(), name = MenuStore.lastName();
                lastServer = new ServerData(name.isBlank() || name.equals(unnamed) ? address : name, address,
                        ServerData.Type.OTHER);
            }
            probe = new ServerPings.Probe(lastServer);
        }
        if (worlds == null) {
            try {
                LevelStorageSource source = mc.getLevelSource();
                worlds = source.loadLevelSummaries(source.findLevelCandidates());
            } catch (Exception e) {
                worlds = CompletableFuture.completedFuture(List.of());
            }
        }
    }

    @Override
    public void removed() {
        if (probe != null) probe.close();
        probe = null;
        worlds = null;
        icons.values().forEach(icon -> {
            if (icon != null) icon.close();
        });
        icons.clear();
        super.removed();
    }

    private LevelSummary lastWorld() {
        if (worlds == null || !worlds.isDone() || worlds.isCompletedExceptionally()) return null;
        LevelSummary latest = null;
        for (LevelSummary world : worlds.join()) {
            if (world.primaryActionActive() && (latest == null || world.getLastPlayed() > latest.getLastPlayed())) latest = world;
        }
        return latest;
    }

    private List<Resume> resumes() {
        Minecraft mc = Minecraft.getInstance();
        List<Resume> list = new ArrayList<>();
        if (probe != null) {
            ServerData data = lastServer;
            list.add(new Resume("server", data.name, MenuStore.joinedAt(data.ip), () -> ConnectScreen.startConnecting(this,
                    mc, ServerAddress.parseString(data.ip), data, false, null)));
        }
        LevelSummary world = lastWorld();
        if (world != null) list.add(new Resume("world", world.getLevelName(), world.getLastPlayed(),
                () -> mc.createWorldOpenFlows().openWorld(world.getLevelId(), () -> mc.gui.setScreen(this))));
        list.sort(Comparator.comparingLong(r -> -r.at()));
        return list;
    }

    private Identifier icon(String key) {
        if (!icons.containsKey(key)) {
            Minecraft mc = Minecraft.getInstance();
            FaviconTexture texture = null;
            try {
                NativeImage image = null;
                LevelSummary world = key.equals("world") ? lastWorld() : null;
                if (world != null && world.getIcon() != null && Files.isRegularFile(world.getIcon())) {
                    try (InputStream in = Files.newInputStream(world.getIcon())) {
                        image = NativeImage.read(in);
                    }
                    texture = FaviconTexture.forWorld(mc.getTextureManager(), world.getLevelId());
                } else if (key.equals("server")) {
                    // it may still arrive with the server's answer
                    if (lastServer.getIconBytes() == null) return null;
                    image = NativeImage.read(lastServer.getIconBytes());
                    texture = FaviconTexture.forServer(mc.getTextureManager(), lastServer.ip);
                }
                if (image != null) texture.upload(image);
            } catch (Exception e) {
                if (texture != null) texture.close();
                texture = null;
            }
            icons.put(key, texture);
        }
        FaviconTexture texture = icons.get(key);
        return texture == null ? null : texture.textureLocation();
    }

    private float resumeHeight(int rows) {
        return 20f + rows * RESUME_ROW + 4f;
    }

    private float resumeTop(int rows) {
        float bottom = MediaBridge.get().hasSession() ? vh - CARD_H - 32 - 8 : vh - 32;
        return bottom - resumeHeight(rows);
    }

    private int resumeAt(double mx, double my, int rows) {
        float x = vw - CARD_W - 20, y = resumeTop(rows) + 20f;
        int row = (int) Math.floor((my - y) / RESUME_ROW);
        return mx >= x && mx < x + CARD_W && row >= 0 && row < rows ? row : -1;
    }

    private void resumeCard(GuiGraphicsExtractor ctx, double mx, double my, float intro, float ease) {
        if (probe != null) probe.tick();
        List<Resume> list = resumes();
        resumeIn += ((list.isEmpty() ? 0f : 1f) - resumeIn) * ease;
        if (list.isEmpty()) return;
        float alpha = intro * resumeIn;
        float x = vw - CARD_W - 20, top = resumeTop(list.size()), h = resumeHeight(list.size());
        resumeY = resumeY < 0f ? top : resumeY + (top - resumeY) * ease;
        float y = resumeY;
        glass(ctx, x, y, CARD_W, h, 16f, alpha);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, tr("Graj dalej", "Keep playing"), x + 12, y + 12.5f,
                white(.6f * alpha), .74f);
        int hover = picker ? -1 : resumeAt(mx, my, list.size());
        for (int i = 0; i < list.size(); i++) {
            Resume r = list.get(i);
            boolean server = r.key().equals("server");
            float ry = y + 20f + i * RESUME_ROW;
            warm[i] += ((i == hover ? 1f : 0f) - warm[i]) * ease;
            if (Theme.background() == 0) {
                Glass.solidCard(ctx, x + 4, ry + 1.5f, CARD_W - 8, RESUME_ROW - 3, 10f, warm[i], warm[i], alpha);
            } else {
                if (warm[i] > .02f) RenderUtils.rounded(ctx, x + 4, ry, CARD_W - 8, RESUME_ROW, 12f, white(.13f * warm[i] * alpha));
            }
            Identifier icon = icon(r.key());
            if (icon != null) ImgSdf.draw(ctx, icon, x + 10, ry + 4, 23, 23, 6f, white(alpha));
            else {
                RenderUtils.rounded(ctx, x + 10, ry + 4, 23, 23, 6f, white(.11f * alpha));
                if (server) RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, GhostGridScreen.letter(r.name()), x + 21.5f,
                        ry + 15.5f, white(.9f * alpha), .95f);
                else RenderUtils.lucide(ctx, Msdf.GLOBE, x + 21.5f, ry + 15.5f, 11f, white(.85f * alpha));
            }
            float room = CARD_W - 40 - 26;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, fit(r.name(), room, .82f), x + 40, ry + 11, white(alpha), .82f);
            float tx = x + 40;
            if (server) {
                MenuDraw.light(ctx, tx + 2f, ry + 21.5f, 4f, ServerPings.colour(lastServer), alpha);
                tx += 8f;
            }
            String sub = server ? ServerPings.brief(lastServer) : tr("Świat", "World") + "  ·  " + MenuText.ago(r.at());
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, fit(sub, room, .68f), tx, ry + 21.5f, white(.6f * alpha), .68f);
            RenderUtils.lucide(ctx, Msdf.PLAY, x + CARD_W - 17 + warm[i] * 1.5f, ry + RESUME_ROW / 2f, 11f,
                    white((.35f + .65f * warm[i]) * alpha));
        }
        if (hover >= 0) ctx.requestCursor(CursorTypes.POINTING_HAND);
    }

    // ---- choosing the background

    private static final float SWATCH_W = 36f, SWATCH_H = 25f, SWATCH_GAP = 5f;
    private boolean picker;
    private float pickerIn;

    private float pickerW() {
        return 7 * (SWATCH_W + SWATCH_GAP) - SWATCH_GAP + 20f;
    }

    private float pickerY() {
        return vh - 34 - 7 - pickerH();
    }

    private float pickerH() {
        int rows = (MenuOptions.choices().size() + 7) / 7;
        return rows * (SWATCH_H + SWATCH_GAP) - SWATCH_GAP + 34f;
    }

    /** The place in the picker under the pointer; the one after the last background is the plus. */
    private int swatchAt(double mx, double my) {
        float x = LEFT - 13 + 10, y = pickerY() + 10;
        for (int i = 0; i <= MenuOptions.choices().size(); i++) {
            if (inside(mx, my, x + i % 7 * (SWATCH_W + SWATCH_GAP), y + i / 7 * (SWATCH_H + SWATCH_GAP),
                    SWATCH_W + SWATCH_GAP - 1, SWATCH_H + SWATCH_GAP - 1)) return i;
        }
        return -1;
    }

    private void drawPicker(GuiGraphicsExtractor ctx, double mx, double my, float ease) {
        pickerIn += ((picker ? 1f : 0f) - pickerIn) * Math.min(1f, ease * 1.3f);
        if (pickerIn < .02f) return;
        ctx.nextStratum();
        float a = pickerIn, x = LEFT - 13, y = pickerY() + (1f - a) * 7f;
        MenuDraw.floating(ctx, x, y, pickerW(), pickerH(), 14f, a);
        int hover = picker ? swatchAt(mx, my) : -1, chosen = MenuOptions.choice();
        List<Integer> choices = MenuOptions.choices();
        for (int i = 0; i <= choices.size(); i++) {
            float sx = x + 10 + i % 7 * (SWATCH_W + SWATCH_GAP), sy = y + 10 + i / 7 * (SWATCH_H + SWATCH_GAP);
            if (i == choices.size()) {
                boolean on = i == hover;
                RenderUtils.rounded(ctx, sx, sy, SWATCH_W, SWATCH_H, 6f, white((on ? .20f : .10f) * a));
                RenderUtils.border(ctx, sx, sy, SWATCH_W, SWATCH_H, 6f, white((on ? .6f : .28f) * a));
                float px = sx + SWATCH_W / 2f, py = sy + SWATCH_H / 2f;
                RenderUtils.rounded(ctx, px - 5f, py - .7f, 10f, 1.4f, .7f, white((on ? 1f : .85f) * a));
                RenderUtils.rounded(ctx, px - .7f, py - 5f, 1.4f, 10f, .7f, white((on ? 1f : .85f) * a));
                continue;
            }
            int choice = choices.get(i);
            int[] c = MenuBackground.colours(choice);
            RenderUtils.roundedGradient(ctx, sx, sy, SWATCH_W, SWATCH_H, 6f, Theme.withAlpha(c[0], a), Theme.withAlpha(c[1], a));
            Identifier thumb = MenuBackground.thumb(choice);
            if (thumb != null) ImgSdf.draw(ctx, thumb, sx, sy, SWATCH_W, SWATCH_H, 6f, white(a));
            if (i == 0) RenderUtils.lucide(ctx, Msdf.MUSIC, sx + SWATCH_W / 2f, sy + SWATCH_H / 2f, 10f, white(.95f * a));
            if (choice == chosen) RenderUtils.border(ctx, sx - 2f, sy - 2f, SWATCH_W + 4, SWATCH_H + 4, 8f, white(.95f * a), 1.3f);
            else if (i == hover) RenderUtils.border(ctx, sx - 1.5f, sy - 1.5f, SWATCH_W + 3, SWATCH_H + 3, 7.5f, white(.5f * a));
        }
        boolean plus = hover == choices.size();
        int named = hover >= 0 && !plus ? choices.get(hover) : chosen;
        String note = OwnPhotos.note();
        String name = !note.isEmpty() ? note
                : plus ? tr("Własne zdjęcie: wrzuć PNG lub JPG do folderu albo na to okno", "Your picture: put a PNG or JPG in the folder or drop it here")
                : named == 0 ? tr("Auto: okładka piosenki, bez muzyki kolor klienta", "Auto: album art, accent color without music")
                : backgroundName(named);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, fit(name, pickerW() - 22, .7f), x + 11, y + pickerH() - 11, white(.72f * a), .7f);
        if (hover >= 0) ctx.requestCursor(CursorTypes.POINTING_HAND);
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
        float middle = vh * .5f - entries.size() * ITEM / 2f + 8f;
        // an open picker pushes the list up, as far as the logo lets it
        float above = Math.max(52f, pickerY() - 6f - entries.size() * ITEM);
        return pickerIn > .02f && above < middle ? middle + (above - middle) * pickerIn : middle;
    }

    private float labelWidth(Entry e) {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, e.label()) * TEXT;
    }

    private int entryAt(double mx, double my) {
        float top = listTop();
        for (int i = 0; i < entries.size(); i++) {
            float y = top + i * ITEM;
            if (my >= y && my < y + ITEM && mx >= LEFT - 14 && mx < LEFT + Math.max(110f, labelWidth(entries.get(i)) + 24f)) {
                return i;
            }
        }
        return -1;
    }

    static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        MenuBackground.draw(ctx, width, height, MenuOptions.choice());
        shade(ctx);
        // everything from here on sits above the copy that the glass looks through
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    /** Soft shade behind the words. */
    void shade(GuiGraphicsExtractor ctx) {
        // one strip for every step of darkness, so no stripes show
        for (int a = 105, x0 = 0; a > 0; a--) {
            int x1 = Math.round(width * .55f * (1f - (float) Math.sqrt((a - .5f) / 105f)));
            if (x1 > x0) ctx.fill(x0, 0, x1, height, a << 24);
            x0 = Math.max(x0, x1);
        }
    }

    static void glass(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, float alpha) {
        MenuDraw.glass(ctx, x, y, w, h, radius, alpha);
    }

    static int white(float alpha) {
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

        ctx.pose().pushMatrix();
        ctx.pose().scale(scale, scale);

        GhostMark.draw(ctx, LEFT + 6, 30, 1, Theme.accent(), intro, animate);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, "GhostVisuals", LEFT + 23, 30, white(intro), 1.2f);

        float top = listTop();
        int hover = keyboard >= 0 ? keyboard : picker ? -1 : entryAt(mx, my);
        if (hover >= 0 && keyboard < 0 && entries.get(hover).active()) ctx.requestCursor(CursorTypes.POINTING_HAND);
        if (hover >= 0 && entries.get(hover).active()) {
            float ty = top + hover * ITEM + 1.5f;
            float tw = labelWidth(entries.get(hover)) + 34f;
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
        if (pillAlpha > .02f) glass(ctx, LEFT - 13, pillY, pillW, ITEM - 3, (ITEM - 3) / 2f, pillAlpha);

        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            float in = Math.clamp(intro * 1.8f - i * .12f, 0f, 1f);
            shift[i] += ((i == hover && e.active() ? 4f : 0f) - shift[i]) * ease;
            float alpha = !e.active() ? .28f : i == hover ? 1f : .74f;
            // no room left under a tall picker: the entry steps aside
            if (pickerIn > .02f && top + (i + 1) * ITEM > pickerY() + 4f) alpha *= 1f - Math.min(1f, pickerIn);
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, e.label(), LEFT + shift[i] - (1f - in) * 14f,
                    top + i * ITEM + ITEM / 2f, white(alpha * in), TEXT);
        }

        clock(ctx, intro);
        player(ctx, mx, my, intro);
        extras(ctx, mx, my, intro, ease);

        ctx.pose().popMatrix();
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    /** What only this menu has: the background, the last places and the lyrics. */
    void extras(GuiGraphicsExtractor ctx, double mx, double my, float intro, float ease) {
        switcher(ctx, mx, my, intro);
        resumeCard(ctx, mx, my, intro, ease);
        lyrics(ctx, intro, ease);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, "GhostVisuals " + Version.get() + "  ·  Minecraft "
                + SharedConstants.getCurrentVersion().name(), vw - 20, vh - 21, white(.45f * intro), .72f);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, "Copyright Mojang AB. Do not distribute!",
                vw - 20, vh - 11, white(.32f * intro), .66f);
        drawPicker(ctx, mx, my, ease);
    }

    private void clock(GuiGraphicsExtractor ctx, float intro) {
        LocalDateTime time = LocalDateTime.now();

        float right = vw - 30;
        RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, time.format(MENU_CLOCK), right, 36,
                white(.96f * intro), 3f);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, time.format(polish ? DATE_PL : DATE_EN),
                right, 59, white(.66f * intro), .9f);
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, Minecraft.getInstance().getUser().getName(), right, 72,
                white(.45f * intro), .82f);
    }

    private String backgroundName(int i) {
        if (i == 0) return "Auto";
        if (i == 1) return tr("Kolor klienta", "Accent color");
        return MenuOptions.own(i) ? OwnPhotos.title(i - MenuOptions.BACKGROUNDS.length) : MenuOptions.BACKGROUNDS[i];
    }

    private void switcher(GuiGraphicsExtractor ctx, double mx, double my, float intro) {
        float x = LEFT - 13, y = vh - 34, w = 150, h = 21;
        glass(ctx, x, y, w, h, h / 2f, intro);
        boolean over = inside(mx, my, x, y, w, h);
        int part = !over ? -1 : mx < x + 26 ? 0 : mx >= x + w - 26 ? 2 : 1;
        if (part == 1 || picker) RenderUtils.rounded(ctx, x + 24, y + 2, w - 48, h - 4, (h - 4) / 2f, white(.11f * intro));
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "‹", x + 12, y + h / 2f - .5f,
                white((part == 0 ? 1f : .5f) * intro), 1.2f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "›", x + w - 12, y + h / 2f - .5f,
                white((part == 2 ? 1f : .5f) * intro), 1.2f);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, fit(tr("Tło: ", "Background: ")
                + backgroundName(MenuOptions.choice()), w - 50, .82f), x + w / 2f, y + h / 2f,
                white((part == 1 || picker ? 1f : .9f) * intro), .82f);
        boolean overClassic = inside(mx, my, x + w + 8, y, classicWidth(), h);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, classicLabel(), x + w + 12, y + h / 2f,
                white((overClassic ? .95f : .42f) * intro), .76f);
        if (over || overClassic) ctx.requestCursor(CursorTypes.POINTING_HAND);
    }

    private String classicLabel() {
        return tr("Zwykłe menu", "Classic menu");
    }

    private float classicWidth() {
        return RenderUtils.stringWidth(Msdf.Face.REGULAR, classicLabel()) * .76f + 8f;
    }

    static final float CARD_W = 196f, CARD_H = 66f;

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
        for (int i = 0; i < 3; i++) {
            float cx = tx + 9 + i * 28;
            boolean over = inside(mx, my, cx - 10, y + 34, 20, 18);
            float cy = y + 43;
            if (over) ctx.requestCursor(CursorTypes.POINTING_HAND);
            if (i != 1) {
                // solid colours only: the icon is made of overlapping pieces
                if (over) RenderUtils.rounded(ctx, cx - 9, cy - 9, 18, 18, 9f, white(.10f * intro));
                MenuDraw.skipIcon(ctx, cx, cy, over ? .94f : .87f, i == 0 ? -1f : 1f,
                        Theme.withAlpha(over ? 0xFFFFFF : 0xC9C9D2, intro));
                continue;
            }
            if (Theme.background() == 0) {
                Glass.solidCard(ctx, cx - 9, cy - 9, 18, 18, 9f, over ? 1f : 0f, 1f, intro);
            } else {
                int tint = Theme.isMono() ? 0xFFFFFF : Theme.accent();
                RenderUtils.rounded(ctx, cx - 9, cy - 9, 18, 18, 9f,
                        Theme.withAlpha(tint, ((Theme.isMono() ? .13f : .26f) + (over ? .10f : 0f)) * intro));
                Sdf.draw(ctx, cx - 9, cy - 9, 18, 18, 9f, .6f, 0f, white((over ? .6f : .42f) * intro), white(.10f * intro));
            }
            if (media.isPlaying()) {
                RenderUtils.rounded(ctx, cx - 3.6f, cy - 4.3f, 2.6f, 8.6f, 1f, white(intro));
                RenderUtils.rounded(ctx, cx + 1f, cy - 4.3f, 2.6f, 8.6f, 1f, white(intro));
            } else {
                MenuDraw.softTriangle(ctx, cx - 2.8f, cx + 4.7f, cy, 4.5f, white(intro));
            }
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

    static String fit(String text, float room, float size) {
        return MenuText.fit(Msdf.Face.MEDIUM, text, room, size);
    }

    static void click() {
        MenuDraw.click();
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
        if (picker) {
            int swatch = swatchAt(mx, my);
            if (swatch >= 0) {
                click();
                List<Integer> choices = MenuOptions.choices();
                if (swatch < choices.size()) MenuOptions.choose(choices.get(swatch));
                else OwnPhotos.openFolder();
                return true;
            }
            if (inside(mx, my, LEFT - 13, pickerY(), pickerW(), pickerH())) return true;
            // the arrows still work while the picker is open, anything else only closes it
            boolean arrows = inside(mx, my, LEFT - 13, vh - 34, 26, 21) || inside(mx, my, LEFT - 13 + 124, vh - 34, 26, 21);
            if (!arrows) {
                picker = false;
                return true;
            }
        }
        int entry = entryAt(mx, my);
        if (entry >= 0) {
            run(entry);
            return true;
        }
        if (clickExtras(mx, my)) return true;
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
        return super.mouseClicked(event, consumed);
    }

    boolean clickExtras(double mx, double my) {
        float x = LEFT - 13, y = vh - 34;
        if (inside(mx, my, x, y, 150, 21)) {
            if (mx < x + 26) MenuOptions.cycle(-1);
            else if (mx >= x + 124) MenuOptions.cycle(1);
            else picker = true;
            click();
            return true;
        }
        if (inside(mx, my, x + 158, y, classicWidth(), 21)) {
            click();
            classic = true;
            Minecraft.getInstance().gui.setScreen(new TitleScreen());
            return true;
        }
        List<Resume> resume = resumes();
        int row = resumeAt(mx, my, resume.size());
        if (row >= 0) {
            click();
            resume.get(row).open().run();
            return true;
        }
        return false;
    }

    /** A picture dropped on the menu becomes its background. */
    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        picker = true;
        OwnPhotos.add(files);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_ESCAPE && picker) {
            picker = false;
            return true;
        }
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
