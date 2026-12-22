package com.astravisuals.client.gui;

import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.astravisuals.client.module.modules.visuals.MainMenu;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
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
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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

    /** Remembers where the game is connecting to, for the connecting screen. */
    public static void joining(String name, String address) {
        joinName = name == null ? "" : name;
        joinAddress = address == null ? "" : address;
    }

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
                || screen instanceof ConnectScreen || screen instanceof GenericMessageScreen;
    }

    public static boolean render(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        if (!skins(screen)) return false;
        if (screen != shown) {
            shown = screen;
            opened = System.nanoTime();
            reasonScroll = 0;
        }
        float intro = Theme.guiAnimations() ? Math.min(1f, (System.nanoTime() - opened) / 3e8f) : 1f;
        intro = 1f - (1f - intro) * (1f - intro) * (1f - intro);

        ctx.nextStratum();
        background(ctx, screen.width, screen.height);
        ctx.nextStratum();

        if (screen instanceof ManageServerScreen) form(screen, ctx, mx, my, delta, intro, "addButton", true);
        else if (screen instanceof DirectJoinServerScreen) form(screen, ctx, mx, my, delta, intro, "selectButton", false);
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
        int choice = 0;
        for (Module m : ModuleManager.getInstance().getModules()) {
            if (m instanceof MainMenu menu) choice = menu.background().getIndex();
        }
        MenuBackground.draw(ctx, width, height, choice, false);
        ctx.fill(0, 0, width, height, 0x5C000000);
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    // ---- the pages

    /** Editing a server and connecting by address: labelled fields, option rows, Cancel and the main button. */
    private static void form(Screen screen, GuiGraphicsExtractor ctx, int mx, int my, float delta, float intro,
                             String mainField, boolean manage) {
        List<EditBox> fields = new ArrayList<>();
        List<AbstractWidget> options = new ArrayList<>();
        AbstractWidget main = null, cancel = null;
        Object primary = field(screen, mainField);
        for (AbstractWidget w : widgets(screen)) {
            if (w instanceof EditBox box) fields.add(box);
            else if (w == primary) main = w;
            else if (key(w.getMessage()).equals("gui.cancel")) cancel = w;
            else options.add(w);
        }
        boolean pl = polish();
        int width = Math.min(248, screen.width - 24);
        int rows = options.size();
        int row = ROW;
        int height = 34 + fields.size() * (10 + row + GAP) + rows * (row + 3) + 6 + row + PAD;
        if (height > screen.height - 8) {
            row = 17;
            height = 34 + fields.size() * (10 + row + GAP) + rows * (row + 3) + 6 + row + PAD;
        }
        int x = (screen.width - width) / 2, y = (screen.height - height) / 2 + Math.round((1f - intro) * 8f);
        glass(ctx, x, y, width, height, 18, intro);
        String title = !manage ? (pl ? "Połącz po adresie" : "Direct connection")
                : key(screen.getTitle()).contains("add") ? (pl ? "Nowy serwer" : "New server")
                : (pl ? "Edytuj serwer" : "Edit server");
        centred(ctx, Msdf.Face.MEDIUM, title, screen.width / 2f, y + 18, width - 30, 1.2f, white(intro));

        int inner = width - PAD * 2, cy = y + 32;
        for (int i = 0; i < fields.size(); i++) {
            EditBox box = fields.get(i);
            boolean name = manage && i == 0 && fields.size() > 1;
            String label = Component.translatable(name ? "manageServer.enterName" : "manageServer.enterIp").getString();
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, label, x + PAD + 3, cy + 4, white(.62f * intro), .72f);
            cy += 10;
            input(ctx, box, x + PAD, cy, inner, row, mx, my, delta, intro);
            cy += row + GAP;
        }
        for (AbstractWidget option : options) {
            place(option, x + PAD, cy, inner, row);
            button(ctx, option, mx, my, delta, intro, Style.PLAIN);
            cy += row + 3;
        }
        cy += 6;
        int half = (inner - 6) / 2;
        if (cancel != null) {
            place(cancel, x + PAD, cy, half, row);
            button(ctx, cancel, mx, my, delta, intro, Style.PLAIN);
        }
        if (main != null) {
            place(main, x + PAD + half + 6, cy, inner - half - 6, row);
            button(ctx, main, mx, my, delta, intro, Style.PRIMARY);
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
            button(ctx, w, mx, my, delta, intro, w == buttons.get(buttons.size() - 1) ? Style.PRIMARY : Style.PLAIN);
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

        boolean motion = Theme.guiAnimations();
        double turn = motion ? System.currentTimeMillis() % 1450L / 1450.0 : 0;
        ctx.pose().pushMatrix();
        ctx.pose().translate(middle,y+23);
        ctx.pose().scale(.62f,.62f);
        AstraMark.draw(ctx,0,0,1,Theme.accent(),intro,motion);
        ctx.pose().popMatrix();
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2 * i / 10.0;
            float age = (float) ((turn - i / 10.0 + 1.0) % 1.0);
            float size = 1.4f + 1.2f * (1f - age);
            RenderUtils.rounded(ctx, middle + (float) Math.cos(angle) * 14f - size / 2f,
                    y + 23 + (float) Math.sin(angle) * 14f - size / 2f, size, size, size / 2f,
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
            if (child instanceof AbstractWidget w && w.visible && !(w instanceof AbstractStringWidget)) list.add(w);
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
        boolean over = w.active && (mx >= x && mx < x + width && my >= y && my < y + height || w.isFocused());
        float radius = Math.min(7f, height / 2f);
        float dim = w.active ? 1f : .4f;
        if (style == Style.PLAIN) {
            RenderUtils.rounded(ctx, x, y, width, height, radius, white((over ? .18f : .08f) * intro * dim));
        } else {
            int colour = style == Style.DANGER ? 0xE5484D : Theme.accent() & 0xFFFFFF;
            RenderUtils.rounded(ctx, x, y, width, height, radius,
                    Theme.withAlpha(colour, (over ? .92f : .70f) * intro * dim));
        }
        RenderUtils.border(ctx, x, y, width, height, radius, over ? Theme.accent(.8f * intro) : white(.16f * intro));
        // white letters vanish on a pale accent
        boolean pale = style == Style.PRIMARY && luminance(Theme.accent()) > .68f;
        int text = Theme.withAlpha(pale ? 0x101116 : 0xFFFFFF, (over ? 1f : .9f) * intro * dim);
        centred(ctx, Msdf.Face.MEDIUM, label, x + width / 2f, y + height / 2f, width - 12, .8f, text);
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
        if (Theme.background() == 0) {
            Glass.solid(ctx, x, y, w, h, radius, alpha);
        } else if (Theme.isBlur()) {
            Glass.frost(ctx, x, y, w, h, radius, alpha, .50f);
        } else if (GlassBackdrop.ready()) {
            float bevel = Math.clamp(Math.min(w, h) * .34f, .5f, 16f);
            Glass.menu(ctx, x, y, w, h, radius, Glass.tint(.28f), alpha, 14f, bevel, 0f);
            RenderUtils.border(ctx, x, y, w, h, radius, white(.12f * alpha));
        } else {
            RenderUtils.rounded(ctx, x, y, w, h, radius, Theme.withAlpha(0x101116, .72f * alpha));
        }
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

    /** The game ships with its real names, so a screen's private state can be read directly. */
    private static Object field(Object target, String name) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                // look in the parent class
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }
}
