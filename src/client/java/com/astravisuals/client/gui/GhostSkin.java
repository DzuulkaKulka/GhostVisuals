package com.astravisuals.client.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Ghost looks for the game's own screens around the server list: editing, direct connection, confirmations,
 * connecting, loading and disconnecting. The screens and their widgets stay the game's (and other mods');
 * only the drawing and the places of the widgets are replaced, so every click still does what it did.
 */
public final class GhostSkin {

    private GhostSkin() {}

    private static final int ROW = 20, GAP = 4, PAD = 14;

    private static Screen shown;
    private static long opened;
    private static int reasonScroll;
    private static String joinName = "", joinAddress = "";
    private static ServerData joined;
    private static final Map<AbstractWidget, Float> warmth = new WeakHashMap<>();
    private static float ease = 1f;
    private static long last;

    /** Remembers where the game is connecting to, for the connecting screen, the way back and the main menu. */
    public static void joining(ServerData data) {
        joined = data;
        joinName = data == null || data.name == null ? "" : data.name;
        joinAddress = data == null || data.ip == null ? "" : data.ip;
        if (!joinAddress.isBlank() && !data.isRealm()) MenuStore.joined(joinName, joinAddress);
    }

    /** Called every tick: forgets the server once a world is open, and stops asking servers nobody looks at. */
    static void tidy(Minecraft mc) {
        if (mc.hasSingleplayerServer()) joined = null;
        ServerData now = mc.getCurrentServer();
        if (now != null && now.isRealm()) joined = null;
        if (check != null && mc.gui.screen() != shown) closeCheck();
    }

    /** One press back to the server that has just let the player go. */
    static void offerReconnect(Screen screen) {
        ServerData data = joined;
        if (data == null || data.isRealm() || joinAddress.isBlank() || !GhostMenuScreen.wanted()
                || field(screen, "parent") instanceof com.mojang.realmsclient.RealmsMainScreen) return;
        // this also runs after a resize, when the old button is still in place
        if (reconnect != null) Screens.getWidgets(screen).remove(reconnect);
        Screen back = field(screen, "parent") instanceof Screen parent ? parent : new GhostMenuScreen();
        reconnect = Button.builder(Component.literal(polish() ? "Połącz ponownie" : "Reconnect"),
                button -> ConnectScreen.startConnecting(back, Minecraft.getInstance(),
                        ServerAddress.parseString(data.ip), data, false, null))
                .bounds(screen.width / 2 - 100, screen.height - 30, 200, 20).build();
        Screens.getWidgets(screen).add(reconnect);
    }

    private static AbstractWidget reconnect;

    public static boolean skins(Screen screen) {
        if (screen == null || !GhostMenuScreen.wanted()) return false;
        if (screen instanceof LevelLoadingScreen) {
            Object reason = field(screen, "reason");
            return reason != null && "OTHER".equals(((Enum<?>) reason).name());
        }
        if (Minecraft.getInstance().level != null) return false;
        if (screen instanceof ProgressScreen) return !Boolean.TRUE.equals(field(screen, "stop"));
        return screen instanceof ManageServerScreen || screen instanceof DirectJoinServerScreen
                || screen instanceof ConfirmScreen || screen instanceof DisconnectedScreen
                || screen instanceof EditWorldScreen || screen instanceof SafetyScreen
                || screen instanceof ConnectScreen || screen instanceof GenericMessageScreen;
    }

    public static boolean render(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        if (!skins(screen)) return false;
        if (screen != shown) {
            shown = screen;
            opened = System.nanoTime();
            reasonScroll = 0;
            closeCheck();
        }
        long now = System.nanoTime();
        ease = Theme.guiAnimations() ? 1f - (float) Math.exp(-Math.min(.1f, (now - last) / 1e9f) * 16f) : 1f;
        last = now;
        float intro = Theme.guiAnimations() ? Math.min(1f, (System.nanoTime() - opened) / 3e8f) : 1f;
        intro = 1f - (1f - intro) * (1f - intro) * (1f - intro);

        ctx.nextStratum();
        background(ctx, screen.width, screen.height);
        ctx.nextStratum();

        if (screen instanceof ManageServerScreen || screen instanceof DirectJoinServerScreen
                || screen instanceof EditWorldScreen) form(screen, ctx, mx, my, delta, intro);
        else if (screen instanceof SafetyScreen) warning(screen, ctx, mx, my, delta, intro);
        else if (screen instanceof ConfirmScreen) confirm((ConfirmScreen) screen, ctx, mx, my, delta, intro);
        else if (screen instanceof DisconnectedScreen) disconnected(screen, ctx, mx, my, delta, intro);
        else waiting(screen, ctx, mx, my, delta, intro);

        ctx.extractDeferredElements(mx, my, delta);
        return true;
    }

    public static void scroll(Screen screen, double amount) {
        if (screen == shown && screen instanceof DisconnectedScreen) reasonScroll -= (int) Math.signum(amount);
    }

    private static void background(GuiGraphicsExtractor ctx, int width, int height) {
        int choice = MenuOptions.background().getIndex();
        MenuBackground.draw(ctx, width, height, choice, false);
        ctx.fill(0, 0, width, height, 0x5C000000);
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    // ---- the pages

    private static ServerPings.Probe check;
    private static String checkText = "";
    private static long checkTyped;

    private static void closeCheck() {
        if (check != null) check.close();
        check = null;
        checkText = "";
    }

    /** Once the typing stops, asks the server under the typed address how it is. */
    private static void check(String address) {
        address = address.strip();
        if (!address.equals(checkText)) {
            closeCheck();
            // an address that is there from the start needs no waiting
            checkTyped = System.nanoTime() - opened < 300_000_000L ? 0L : System.nanoTime();
            checkText = address;
        }
        if (check == null && complete(address) && System.nanoTime() - checkTyped > 900_000_000L) {
            check = new ServerPings.Probe(new ServerData("", address, ServerData.Type.OTHER));
        }
        if (check != null) check.tick();
    }

    private static boolean complete(String address) {
        if (!ServerAddress.isValidAddress(address)) return false;
        String host = ServerAddress.parseString(address).getHost();
        int dot = host.lastIndexOf('.');
        return host.equals("localhost") || dot > 0 && dot < host.length() - 1 || host.indexOf(':') >= 0;
    }

    private static void checkStrip(GuiGraphicsExtractor ctx, int x, int y, int width, float intro) {
        RenderUtils.rounded(ctx, x, y, width, 26, 9, white(.06f * intro));
        float mid = y + 13f;
        if (check == null) {
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, checkText.isEmpty()
                    ? MenuText.tr("Po wpisaniu adresu pokażę, czy serwer działa", "Type an address to see if the server is up")
                    : complete(checkText) ? MenuText.tr("Sprawdzam...", "Checking...")
                    : MenuText.tr("Adres jest jeszcze niepełny", "The address is not complete yet"),
                    x + width / 2f, mid, white(.42f * intro), .68f);
            return;
        }
        ServerData data = check.data;
        boolean up = ServerPings.answered(data);
        MenuDraw.light(ctx, x + 12, mid, 5.5f, ServerPings.colour(data), intro);
        String title = up ? MenuText.tr("Serwer działa", "The server is up") : ServerPings.unreachable(data)
                ? MenuText.tr("Serwer nie odpowiada", "The server does not answer") : MenuText.tr("Sprawdzam...", "Checking...");
        String about = up ? MenuText.plain(data.motd) : "";
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, title, x + 21, about.isEmpty() ? mid : y + 8.5f, white(.92f * intro), .72f);
        if (!about.isEmpty()) RenderUtils.textCentered(ctx, Msdf.Face.REGULAR,
                MenuText.fit(Msdf.Face.REGULAR, about, width - 90, .64f), x + 21, y + 18, white(.55f * intro), .64f);
        if (up) {
            MenuDraw.bars(ctx, x + width - 9, mid + 3.6f, data.ping, false, ServerPings.colour(data), intro);
            RenderUtils.textRight(ctx, Msdf.Face.REGULAR, MenuText.fit(Msdf.Face.REGULAR, ServerPings.brief(data), 62, .66f),
                    x + width - 26, mid, white(.7f * intro), .66f);
        }
    }

    /** Editing a server or a world and connecting by address: labelled fields, options, Cancel and the main button. */
    private static void form(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta, float intro) {
        boolean world = screen instanceof EditWorldScreen, manage = screen instanceof ManageServerScreen;
        List<EditBox> fields = new ArrayList<>();
        List<AbstractWidget> options = new ArrayList<>();
        AbstractWidget main = null, cancel = null;
        Object primary = world ? null : field(screen, manage ? "addButton" : "selectButton");
        for (AbstractWidget w : widgets(screen)) {
            if (w instanceof EditBox box) fields.add(box);
            else if (w == primary || key(w.getMessage()).equals("selectWorld.edit.save")) main = w;
            else if (key(w.getMessage()).equals("gui.cancel")) cancel = w;
            else options.add(w);
        }
        boolean pl = polish();
        int width = Math.min(world ? 300 : 264, screen.width - 24);
        int columns = world ? 2 : 1, rows = (options.size() + columns - 1) / columns;
        int row = ROW, strip = world || fields.isEmpty() ? 0 : 31;
        int height = 34 + fields.size() * (10 + row + GAP) + strip + rows * (row + 3) + 6 + row + PAD;
        if (height > screen.height - 8) {
            row = 17;
            height = 34 + fields.size() * (10 + row + GAP) + strip + rows * (row + 3) + 6 + row + PAD;
        }
        if (height > screen.height - 8) {
            height -= strip;
            strip = 0;
        }
        int x = (screen.width - width) / 2, y = (screen.height - height) / 2 + Math.round((1f - intro) * 8f);
        glass(ctx, x, y, width, height, 18, intro);
        String title = world ? (pl ? "Edytuj świat" : "Edit world") : !manage ? (pl ? "Połącz po adresie" : "Direct connection")
                : key(screen.getTitle()).contains("add") ? (pl ? "Nowy serwer" : "New server")
                : (pl ? "Edytuj serwer" : "Edit server");
        centred(ctx, Msdf.Face.MEDIUM, title, screen.width / 2f, y + 18, width - 30, 1.2f, white(intro));

        int inner = width - PAD * 2, cy = y + 32;
        for (int i = 0; i < fields.size(); i++) {
            EditBox box = fields.get(i);
            boolean name = manage && i == 0 && fields.size() > 1;
            String label = Component.translatable(world ? "selectWorld.enterName" : name ? "manageServer.enterName"
                    : "manageServer.enterIp").getString();
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, label, x + PAD + 3, cy + 4, white(.62f * intro), .72f);
            cy += 10;
            input(ctx, box, x + PAD, cy, inner, row, mx, my, delta, intro);
            cy += row + GAP;
        }
        if (strip > 0) {
            check(fields.get(manage && fields.size() > 1 ? 1 : 0).getValue());
            checkStrip(ctx, x + PAD, cy, inner, intro);
            cy += strip;
        }
        int half = (inner - 6) / 2;
        for (int i = 0; i < options.size(); i++) {
            AbstractWidget option = options.get(i);
            boolean whole = columns == 1 || i == options.size() - 1 && i % 2 == 0;
            place(option, x + PAD + (i % columns) * (half + 6), cy, whole ? inner : i % 2 == 0 ? half : inner - half - 6, row);
            button(ctx, option, mx, my, delta, intro, Style.PLAIN);
            if (i % columns == columns - 1 || i == options.size() - 1) cy += row + 3;
        }
        cy += 6;
        if (cancel != null) {
            place(cancel, x + PAD, cy, half, row);
            button(ctx, cancel, mx, my, delta, intro, Style.PLAIN);
        }
        if (main != null) {
            place(main, x + PAD + half + 6, cy, inner - half - 6, row);
            button(ctx, main, mx, my, delta, intro, Style.PRIMARY);
        }
    }

    /** The game's word of caution before the first visit to the server list. */
    private static void warning(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta, float intro) {
        int width = Math.min(320, screen.width - 24), inner = width - PAD * 2;
        Paragraph lines = lay(field(screen, "message") instanceof Component text ? text : Component.empty(), inner, .8f);
        Checkbox box = null;
        List<AbstractWidget> buttons = new ArrayList<>();
        for (AbstractWidget w : widgets(screen)) {
            if (w instanceof Checkbox c) box = c;
            else buttons.add(w);
        }
        int count = Math.min(lines.size(), Math.max(3, (screen.height - 8 - 66 - 24 - ROW - PAD - 8) / 10));
        int height = 66 + count * 10 + 8 + (box == null ? 0 : 24) + ROW + PAD;
        int x = (screen.width - width) / 2, y = (screen.height - height) / 2 + Math.round((1f - intro) * 8f);
        glass(ctx, x, y, width, height, 18, intro);
        float middle = screen.width / 2f;
        RenderUtils.rounded(ctx, middle - 15, y + 11, 30, 30, 15, Theme.withAlpha(0xFFD966, .18f * intro));
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "!", middle, y + 26, Theme.withAlpha(0xFFD966, intro), 1.6f);
        centred(ctx, Msdf.Face.MEDIUM, screen.getTitle().getString(), middle, y + 53, inner, 1.05f, white(intro));
        int cy = y + 66;
        for (int i = 0; i < count; i++) {
            lines.draw(ctx, i, middle, cy, Msdf.Face.REGULAR, white(.72f * intro));
            cy += 10;
        }
        cy += 8;
        if (box != null) {
            String label = box.getMessage().getString();
            int wide = Math.min(inner, Math.round(RenderUtils.stringWidth(Msdf.Face.REGULAR, label) * .76f) + 20);
            place(box, Math.round(middle - wide / 2f), cy, wide, 16);
            boolean over = inside(box, mx, my);
            float on = warm(box, box.selected());
            RenderUtils.rounded(ctx, box.getX(), cy + 2, 12, 12, 4, Theme.withAlpha(0x07080B, .55f * intro));
            RenderUtils.rounded(ctx, box.getX(), cy + 2, 12, 12, 4, Theme.withAlpha(Theme.accent(), on * .85f * intro));
            RenderUtils.border(ctx, box.getX(), cy + 2, 12, 12, 4, white((over || box.isFocused() ? .6f : .25f) * intro));
            if (on > .05f) RenderUtils.lucide(ctx, Msdf.CHECK, box.getX() + 6, cy + 8, 8.5f, white(on * intro));
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, label, box.getX() + 18, cy + 8, white((over ? 1f : .75f) * intro), .76f);
            if (over) ctx.requestCursor(CursorTypes.POINTING_HAND);
            cy += 24;
        }
        int n = buttons.size(), each = n == 0 ? 0 : (inner - 6 * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            // the way back stands on the left, as on every other page
            AbstractWidget w = buttons.get(n - 1 - i);
            place(w, x + PAD + i * (each + 6), cy, each, ROW);
            button(ctx, w, mx, my, delta, intro, i == n - 1 ? Style.PRIMARY : Style.PLAIN);
        }
    }

    private static void confirm(ConfirmScreen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta,
                                float intro) {
        Minecraft mc = Minecraft.getInstance();
        boolean delete = key(screen.getTitle()).contains("delete");
        int width = Math.min(268, screen.width - 24);
        Object message = field(screen, "message");
        Paragraph lines = lay(message instanceof Component text ? text : Component.empty(), width - PAD * 2, .8f);
        Object yes = field(screen, "yesButton"), no = field(screen, "noButton");
        List<AbstractWidget> others = new ArrayList<>();
        for (AbstractWidget w : widgets(screen)) if (w != yes && w != no) others.add(w);
        Paragraph heading = lay(screen.getTitle(), width - PAD * 2, 1f);
        int top = delete ? 48 : 14;
        int most = Math.max(2, (screen.height - 8 - top - heading.size() * 12 - others.size() * 23 - 48) / 10);
        int shownLines = Math.min(lines.size(), most);
        int height = top + heading.size() * 12 + 6 + shownLines * 10 + 8 + others.size() * 23 + ROW + PAD;
        int x = (screen.width - width) / 2, y = (screen.height - height) / 2 + Math.round((1f - intro) * 8f);
        glass(ctx, x, y, width, height, 18, intro);
        float middle = screen.width / 2f;
        if (delete) {
            RenderUtils.rounded(ctx, middle - 15, y + 11, 30, 30, 15, Theme.withAlpha(0xFF6464, .20f * intro));
            RenderUtils.lucide(ctx, Msdf.TRASH, middle, y + 26, 15, Theme.withAlpha(0xFF8A8A, intro));
        }
        int cy = y + top;
        for (int i = 0; i < heading.size(); i++) {
            heading.draw(ctx, i, middle, cy, Msdf.Face.MEDIUM, white(intro));
            cy += 12;
        }
        cy += 6;
        for (int i = 0; i < shownLines; i++) {
            lines.draw(ctx, i, middle, cy, Msdf.Face.REGULAR, white(.62f * intro));
            cy += 10;
        }
        cy += 8;
        for (AbstractWidget w : others) {
            place(w, x + PAD, cy, width - PAD * 2, ROW);
            button(ctx, w, mx, my, delta, intro, Style.PLAIN);
            cy += 23;
        }
        int inner = width - PAD * 2, half = (inner - 6) / 2;
        if (no instanceof AbstractWidget w) {
            place(w, x + PAD, cy, half, ROW);
            button(ctx, w, mx, my, delta, intro, Style.PLAIN);
        }
        if (yes instanceof AbstractWidget w) {
            place(w, x + PAD + half + 6, cy, inner - half - 6, ROW);
            button(ctx, w, mx, my, delta, intro, delete ? Style.DANGER : Style.PRIMARY);
        }
    }

    private static void disconnected(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta,
                                     float intro) {
        int width = Math.min(300, screen.width - 24);
        Paragraph lines = lay(field(screen, "details") instanceof DisconnectionDetails details
                ? details.reason() : Component.empty(), width - PAD * 2, .82f);
        List<AbstractWidget> buttons = widgets(screen);
        AbstractWidget best = buttons.contains(reconnect) ? reconnect : buttons.isEmpty() ? null : buttons.getLast();
        if (best == reconnect && best != null) {
            buttons.remove(best);
            buttons.addFirst(best);
        }
        int most = Math.max(3, (screen.height - 8 - 66 - buttons.size() * 23 - PAD) / 10);
        int count = Math.min(lines.size(), most);
        reasonScroll = Math.clamp(reasonScroll, 0, lines.size() - count);
        int height = 66 + count * 10 + 10 + buttons.size() * 23 + PAD - 3;
        int x = (screen.width - width) / 2, y = (screen.height - height) / 2 + Math.round((1f - intro) * 8f);
        glass(ctx, x, y, width, height, 18, intro);
        float middle = screen.width / 2f;
        RenderUtils.rounded(ctx, middle - 15, y + 11, 30, 30, 15, Theme.withAlpha(0xFF6464, .20f * intro));
        RenderUtils.lucide(ctx, Msdf.CROSS, middle, y + 26, 14, Theme.withAlpha(0xFF8A8A, intro));
        centred(ctx, Msdf.Face.MEDIUM, screen.getTitle().getString(), middle, y + 53, width - 24, 1.1f, white(intro));
        int cy = y + 66;
        for (int i = 0; i < count; i++) {
            lines.draw(ctx, reasonScroll + i, middle, cy, Msdf.Face.REGULAR, white(.82f * intro));
            cy += 10;
        }
        if (lines.size() > count) {
            float track = count * 10f, bar = Math.max(8f, track * count / lines.size());
            RenderUtils.rounded(ctx, x + width - 8, y + 66 + (track - bar) * reasonScroll / (lines.size() - count),
                    2.5f, bar, 1.2f, white(.35f * intro));
        }
        cy += 10;
        for (AbstractWidget w : buttons) {
            place(w, x + PAD + 20, cy, width - PAD * 2 - 40, ROW);
            button(ctx, w, mx, my, delta, intro, w == best ? Style.PRIMARY : Style.PLAIN);
            cy += 23;
        }
    }

    /** Connecting, loading a world and the short "please wait" messages. */
    private static void waiting(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta, float intro) {
        boolean pl = polish();
        String title = screen.getTitle().getString(), name = "", status = "", notice = "";
        float progress = -1f;
        if (screen instanceof ConnectScreen) {
            title = pl ? "Łączenie z serwerem" : "Connecting to server";
            String unnamed = Component.translatable("selectServer.defaultName").getString();
            name = joinName.isBlank() || joinName.equals(unnamed) ? joinAddress
                    : joinName.equals(joinAddress) ? joinName : joinName + "  ·  " + joinAddress;
            if (field(screen, "status") instanceof Component text) status = text.getString();
            notice = proxyNotice();
            long seconds = (System.nanoTime() - opened) / 1_000_000_000L;
            if (seconds >= 3) status = (status.isEmpty() ? "" : status + "  ·  ") + seconds + " s";
        } else if (screen instanceof LevelLoadingScreen) {
            title = pl ? "Wczytywanie świata" : "Loading world";
            if (field(screen, "smoothedProgress") instanceof Float value) progress = value;
        } else if (screen instanceof ProgressScreen) {
            if (field(screen, "header") instanceof Component text) title = text.getString();
            if (field(screen, "stage") instanceof Component text) status = text.getString();
            if (field(screen, "progress") instanceof Integer value && value > 0) progress = value / 100f;
        }
        List<AbstractWidget> buttons = widgets(screen);
        int width = Math.min(248, screen.width - 24);
        Paragraph extra = lay(Component.literal(notice.replaceAll("§.", "").strip()), width - PAD * 2, .76f);
        int height = 56 + (name.isEmpty() ? 0 : 14) + (status.isEmpty() ? 0 : 13) + (progress >= 0 ? 18 : 0)
                + extra.size() * 10 + (buttons.isEmpty() ? 6 : 8 + buttons.size() * 23) + 8;
        int x = (screen.width - width) / 2, y = (screen.height - height) / 2 + Math.round((1f - intro) * 8f);
        glass(ctx, x, y, width, height, 18, intro);
        float middle = screen.width / 2f;

        double turn = System.currentTimeMillis() % 1100L / 1100.0;
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2 * i / 10.0;
            float age = (float) ((turn - i / 10.0 + 1.0) % 1.0);
            float size = 2.2f + 1.6f * (1f - age);
            RenderUtils.rounded(ctx, middle + (float) Math.cos(angle) * 10f - size / 2f,
                    y + 23 + (float) Math.sin(angle) * 10f - size / 2f, size, size, size / 2f,
                    Theme.withAlpha(Theme.accent(), (.18f + .82f * (1f - age)) * intro));
        }
        centred(ctx, Msdf.Face.MEDIUM, title, middle, y + 47, width - 24, 1.1f, white(intro));
        int cy = y + 56;
        if (!name.isEmpty()) {
            centred(ctx, Msdf.Face.REGULAR, name, middle, cy + 5, width - 24, .8f, white(.65f * intro));
            cy += 14;
        }
        if (!status.isEmpty()) {
            centred(ctx, Msdf.Face.REGULAR, status, middle, cy + 5, width - 24, .76f, white(.45f * intro));
            cy += 13;
        }
        if (progress >= 0) {
            float part = Math.clamp(progress, 0f, 1f), inner = width - PAD * 2;
            RenderUtils.rounded(ctx, x + PAD, cy + 3, inner, 4, 2, white(.16f * intro));
            if (part > .01f) RenderUtils.rounded(ctx, x + PAD, cy + 3, inner * part, 4, 2,
                    Theme.withAlpha(Theme.accent(), intro));
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, Math.round(part * 100) + "%", middle, cy + 13,
                    white(.55f * intro), .7f);
            cy += 18;
        }
        for (int i = 0; i < extra.size(); i++) {
            extra.draw(ctx, i, middle, cy + 2, Msdf.Face.REGULAR, Theme.withAlpha(0xFFD966, intro));
            cy += 10;
        }
        cy += 8;
        for (AbstractWidget w : buttons) {
            place(w, x + PAD + 30, cy, width - PAD * 2 - 60, ROW);
            button(ctx, w, mx, my, delta, intro, Style.PLAIN);
            cy += 23;
        }
    }

    // ---- pieces

    /**
     * Wrapped text in the client's smooth font. Messages carrying their own colours or styles (server kick
     * reasons) keep the game's lettering, so nothing the server wrote gets lost.
     */
    private record Paragraph(List<String> smooth, List<FormattedCharSequence> rich, float scale) {
        int size() {
            return rich == null ? smooth.size() : rich.size();
        }

        void draw(GuiGraphicsExtractor ctx, int line, float middle, int top, Msdf.Face face, int color) {
            if (rich == null) RenderUtils.textCenteredX(ctx, face, smooth.get(line), middle, top + 4, color, scale);
            else ctx.centeredText(Minecraft.getInstance().font, rich.get(line), (int) middle, top, color);
        }
    }

    private static Paragraph lay(Component text, int room, float scale) {
        boolean styled = text.visit((look, part) -> look.getColor() != null || look.isBold() || look.isItalic()
                || look.isUnderlined() || look.isStrikethrough() || look.isObfuscated() || part.indexOf('§') >= 0
                ? Optional.of(true) : Optional.<Boolean>empty(), net.minecraft.network.chat.Style.EMPTY).isPresent();
        if (styled) return new Paragraph(null, Minecraft.getInstance().font.split(text, room), scale);
        List<String> lines = new ArrayList<>();
        String all = text.getString();
        if (all.isEmpty()) return new Paragraph(lines, null, scale);
        for (String hard : all.split("\n")) {
            String line = "";
            for (String word : hard.split(" ")) {
                String grown = line.isEmpty() ? word : line + " " + word;
                if (RenderUtils.stringWidth(Msdf.Face.MEDIUM, grown) * scale <= room) {
                    line = grown;
                    continue;
                }
                if (!line.isEmpty()) lines.add(line);
                line = word;
                while (line.length() > 1 && RenderUtils.stringWidth(Msdf.Face.MEDIUM, line) * scale > room) {
                    int n = line.length() - 1;
                    while (n > 1 && RenderUtils.stringWidth(Msdf.Face.MEDIUM, line.substring(0, n)) * scale > room) n--;
                    lines.add(line.substring(0, n));
                    line = line.substring(n);
                }
            }
            lines.add(line);
        }
        return new Paragraph(lines, null, scale);
    }

    private enum Style { PLAIN, PRIMARY, DANGER }

    /** Everything that can be pressed or typed into; plain text widgets are replaced by our own lettering. */
    private static List<AbstractWidget> widgets(Screen screen) {
        List<AbstractWidget> list = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget w && w.visible && !(w instanceof AbstractStringWidget)
                    && !(w instanceof net.minecraft.client.gui.components.FittingMultiLineTextWidget)) list.add(w);
        }
        return list;
    }

    private static void place(AbstractWidget w, int x, int y, int width, int height) {
        w.setWidth(width);
        w.setHeight(height);
        w.setX(x);
        w.setY(y);
    }

    private static void input(GuiGraphicsExtractor ctx, EditBox box, int x, int y, int width, int height,
                              int mx, int my, float delta, float intro) {
        RenderUtils.rounded(ctx, x, y, width, height, 8, Theme.withAlpha(0x07080B, .55f * intro));
        RenderUtils.border(ctx, x, y, width, height, 8, box.isFocused()
                ? Theme.withAlpha(Theme.accent(), .9f * intro) : white(.16f * intro));
        box.setBordered(false);
        place(box, x + 8, y + (height - 8) / 2, width - 16, 11);
        box.extractRenderState(ctx, mx, my, delta);
    }

    private static void button(GuiGraphicsExtractor ctx, AbstractWidget w, int mx, int my, float delta, float intro,
                               Style style) {
        String label = w.getMessage().getString();
        if (label.isBlank()) {
            w.extractRenderState(ctx, mx, my, delta);
            return;
        }
        int x = w.getX(), y = w.getY(), width = w.getWidth(), height = w.getHeight();
        float over = warm(w, w.active && (inside(w, mx, my) || w.isFocused()));
        if (w.active && inside(w, mx, my)) ctx.requestCursor(CursorTypes.POINTING_HAND);
        float radius = height / 2f;
        float dim = w.active ? 1f : .4f;
        if (style == Style.PLAIN) {
            RenderUtils.rounded(ctx, x, y, width, height, radius, white((.08f + .10f * over) * intro * dim));
        } else {
            int colour = style == Style.DANGER ? 0xE5484D : Theme.accent() & 0xFFFFFF;
            RenderUtils.rounded(ctx, x, y, width, height, radius,
                    Theme.withAlpha(colour, (.70f + .22f * over) * intro * dim));
        }
        RenderUtils.border(ctx, x, y, width, height, radius, white((.12f + .30f * over) * intro));
        // white letters vanish on a pale accent
        boolean pale = style == Style.PRIMARY && luminance(Theme.accent()) > .68f;
        int text = Theme.withAlpha(pale ? 0x101116 : 0xFFFFFF, (.9f + .1f * over) * intro * dim);
        centred(ctx, Msdf.Face.MEDIUM, label, x + width / 2f, y + height / 2f, width - 12, .8f, text);
    }

    private static boolean inside(AbstractWidget w, int mx, int my) {
        return MenuDraw.inside(mx, my, w.getX(), w.getY(), w.getWidth(), w.getHeight());
    }

    private static float warm(AbstractWidget w, boolean on) {
        float v = warmth.getOrDefault(w, 0f);
        v += ((on ? 1f : 0f) - v) * ease;
        warmth.put(w, v);
        return v;
    }

    private static float luminance(int c) {
        return ((c >> 16 & 255) * .3f + (c >> 8 & 255) * .6f + (c & 255) * .1f) / 255f;
    }

    /** Centred text that first shrinks, then ends in an ellipsis, so it never leaves its box. */
    private static void centred(GuiGraphicsExtractor ctx, Msdf.Face face, String text, float x, float y, float room,
                                float size, int color) {
        float width = RenderUtils.stringWidth(face, text);
        float fit = Math.max(size * .8f, Math.min(size, room / Math.max(1f, width)));
        if (width * fit > room) {
            int n = text.length();
            while (n > 1 && RenderUtils.stringWidth(face, text.substring(0, n) + "…") * fit > room) n--;
            text = text.substring(0, n).stripTrailing() + "…";
        }
        RenderUtils.textCenteredX(ctx, face, text, x, y, color, fit);
    }

    private static void glass(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                              float alpha) {
        RenderUtils.shadow(ctx, x, y, w, h, radius, 18, 0, .42f * alpha);
        MenuDraw.glass(ctx, x, y, w, h, radius, alpha);
    }

    private static int white(float alpha) {
        return Theme.withAlpha(0xFFFFFF, alpha);
    }

    private static boolean polish() {
        return Minecraft.getInstance().options.languageCode.startsWith("pl");
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    /** vProxyManager's line about the proxy used for this connection, if that mod is here. */
    private static String proxyNotice() {
        if (!FabricLoader.getInstance().isModLoaded("vproxymanager")) return "";
        try {
            Object notice = Class.forName("de.vortexnetwork.vproxymanager.ProxyManagerClient")
                    .getMethod("joinNotice").invoke(null);
            return notice == null ? "" : notice.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Private state of the game's screens (opened by the access widener, as names differ between game versions). */
    private static Object field(Screen screen, String name) {
        return switch (screen) {
            case DisconnectedScreen s -> name.equals("parent") ? s.parent : s.details;
            //#if 26.2 1.21.11
            case LevelLoadingScreen s -> name.equals("reason") ? s.reason : (Object) s.smoothedProgress;
            case ConfirmScreen s -> name.equals("message") ? s.message : name.equals("yesButton") ? s.yesButton : s.noButton;
            //#else
            //$ case net.minecraft.client.gui.screens.ReceivingLevelScreen s -> s.reason;
            //$ case ConfirmScreen s -> name.equals("message") ? s.message : answer(s, name.equals("yesButton") ? s.yesButton : s.noButton);
            //#endif
            case ProgressScreen s -> switch (name) {
                case "stop" -> s.stop;
                case "header" -> s.header;
                case "stage" -> s.stage;
                default -> (Object) s.progress;
            };
            case ManageServerScreen s -> s.addButton;
            case DirectJoinServerScreen s -> s.selectButton;
            case ConnectScreen s -> s.status;
            case net.minecraft.client.gui.screens.multiplayer.WarningScreen s -> s.message;
            default -> null;
        };
    }
    //#if 1.21.4
    //$
    //$ private static AbstractWidget answer(ConfirmScreen screen, Component text) {
    //$     for (AbstractWidget w : widgets(screen)) if (w.getMessage().equals(text)) return w;
    //$     return null;
    //$ }
    //#endif
}
