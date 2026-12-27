package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A Ghost menu page of servers or worlds. Square tiles by default; the switch in the corner also offers a list,
 * wide cards and small tiles. All four share the search, the sorting, the pins and the little menus.
 */
public abstract class GhostGridScreen extends Screen {

    private static final float TOP = 66f, BOTTOM = 44f;
    private static final int TILES = 0, LIST = 1, CARDS = 2, SMALL = 3;

    /** One line of a tile's little menu. {@code icon} is a lucide code point, 0 for none and -1 for the pencil. */
    protected record Action(String label, int icon, boolean danger, Runnable run) {}

    /**
     * @param icon  picture of the world or server, null to show the glyph or the first letter
     * @param glyph lucide code point, 0 for the letter and -1 for a plus
     * @param dot   small status light in the corner, 0 for none
     */
    protected record Tile(String key, String name, String sub, Identifier icon, int glyph, int dot,
                          Runnable open, List<Action> actions, Info info) {}

    /**
     * What the bigger layouts and the hover card show besides the name.
     *
     * @param pin     id to pin by, empty when this tile cannot be pinned
     * @param search  more words the search looks through
     * @param about   the server's own message, null to show {@code line}
     * @param players players online, -1 if unknown; {@code most} is the room
     * @param ping    milliseconds, -1 if unknown, -2 when this tile has no connection at all
     * @param side    text at the right edge when there are no players to show
     * @param facts   label and value pairs of the hover card
     * @param extra   further lines of the hover card, in the server's own colours
     */
    protected record Info(String pin, String search, Component about, String line, int players, int most, long ping,
                          boolean waiting, String side, List<String[]> facts, List<Component> extra) {
        static final Info NONE = new Info("", "", null, "", -1, 0, -2, false, "", List.of(), List.of());
    }

    protected record Sort(String label, Comparator<Tile> order) {}

    protected record Button(String label, Runnable run) {}

    /** Draws a small picture inside a chip. */
    protected interface Picture {
        void draw(GuiGraphicsExtractor ctx, float x, float y, float size, float alpha);
    }

    /** A small pill in the top right corner, next to the heading. */
    protected record Chip(String label, Picture picture, Runnable run) {}

    protected final Screen parent;
    private final String page;
    protected boolean polish;

    private List<Tile> all = List.of(), tiles = List.of();
    private List<Button> buttons = List.of();
    private float scroll, scrollTarget;
    /** Where each tile is on its way to its place: x, y, w, h, before scrolling. */
    private final Map<String, float[]> places = new HashMap<>();
    private final Map<String, Float> glow = new HashMap<>();
    private final Map<Component, Lettering> messages = new IdentityHashMap<>();
    private int keyboard = -1;
    private int lastMouseX = -1, lastMouseY = -1;
    private Tile popup;
    private float popupX, popupY, popupIn;
    private long last = System.nanoTime();
    private final long opened = System.nanoTime();
    private float scale = 1f, vw, vh, ease = 1f;
    private float shapedWidth, shapedHeight;

    private String search = "";
    private long typed;
    private String pressed;
    private double pressX, pressY, dragX, dragY;
    private boolean dragging, scrolling;
    private String resting = "";
    private long restingSince;
    private float cardIn;
    private String notice = "";
    private long noticeSince;
    private float glider = -1f;

    private record Lettering(float room, int most, List<FormattedCharSequence> lines) {}

    protected GhostGridScreen(Screen parent, String title) {
        super(Component.literal(title));
        this.parent = parent;
        this.page = title.toLowerCase(Locale.ROOT);
    }

    protected abstract String heading();

    /** Shown under the heading. */
    protected abstract String summary();

    protected abstract List<Tile> tiles();

    protected abstract List<Button> buttons();

    /** Ways to order the tiles; the first one keeps the page's own order. */
    protected abstract List<Sort> sorts();

    protected List<Chip> chips() {
        return List.of();
    }

    /** Whether tiles may be dragged into another order. */
    protected boolean movable(Tile tile) {
        return false;
    }

    /** Puts one tile where another one is now. */
    protected void move(String key, String to) {}

    /** The tile was let go in its new place. */
    protected void moved() {}

    protected void refresh() {}

    /** The pointer rests on this tile and its card is open. */
    protected void resting(String key) {}

    // ---- layout

    private float chipWidth(Chip chip) {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, chip.label()) * .72f + 29f;
    }

    private float chipsLeft(List<Chip> chips) {
        float total = -5f;
        for (Chip chip : chips) total += chipWidth(chip) + 5f;
        return vw - 18f - total;
    }

    protected String tr(String pl, String en) {
        return polish ? pl : en;
    }

    @Override
    protected void init() {
        polish = MenuText.polish();
        popup = null;
        pressed = null;
        dragging = scrolling = false;
    }

    private void layout() {
        scale = Math.min(1f, Math.min(height / 240f, width / 420f));
        vw = width / scale;
        vh = height / scale;
    }

    private int mode() {
        return Math.clamp(MenuStore.layout(page), 0, 3);
    }

    private float gap() {
        return switch (mode()) {
            case LIST -> 6f;
            case TILES -> 10f;
            default -> 8f;
        };
    }

    private float cellW() {
        return switch (mode()) {
            case LIST -> Math.min(vw - 60f, 560f);
            case CARDS -> {
                int n = cardColumns();
                yield Math.min(250f, (vw - 60f - (n - 1) * gap()) / n);
            }
            case SMALL -> 58f;
            default -> 82f;
        };
    }

    private float cellH() {
        return switch (mode()) {
            case LIST -> 42f;
            case CARDS -> 66f;
            case SMALL -> 58f;
            default -> 82f;
        };
    }

    private int cardColumns() {
        return Math.clamp((int) ((vw - 60f + gap()) / 188f), 1, 4);
    }

    /** Counted from every tile, not only the found ones, so searching does not shift the whole page. */
    private int columns() {
        if (mode() == LIST) return 1;
        int fit = (int) Math.floor((vw - 60f + gap() + .01f) / (cellW() + gap()));
        return Math.clamp(Math.min(fit, all.size()), 1, mode() == CARDS ? 4 : mode() == SMALL ? 14 : 7);
    }

    private float gridLeft() {
        return (vw - (columns() * (cellW() + gap()) - gap())) / 2f;
    }

    private float maxScroll() {
        int rows = (tiles.size() + columns() - 1) / columns();
        return Math.max(0f, rows * (cellH() + gap()) - gap() + 8f - (vh - TOP - BOTTOM));
    }

    private float tileX(int i) {
        return gridLeft() + (i % columns()) * (cellW() + gap());
    }

    private float tileY(int i) {
        return TOP + 4f + (i / columns()) * (cellH() + gap()) - scroll;
    }

    private int tileAt(double mx, double my) {
        if (my < TOP || my >= vh - BOTTOM) return -1;
        for (int i = 0; i < tiles.size(); i++) {
            if (inside(mx, my, tileX(i), tileY(i), cellW(), cellH())) return i;
        }
        return -1;
    }

    private int indexOf(String key) {
        for (int i = 0; i < tiles.size(); i++) if (tiles.get(i).key().equals(key)) return i;
        return -1;
    }

    /** The corner that opens the little menu. */
    private boolean overMore(double mx, double my, int i) {
        if (i < 0 || tiles.get(i).actions().isEmpty()) return false;
        float x = tileX(i) + cellW(), y = tileY(i);
        return switch (mode()) {
            case LIST -> inside(mx, my, x - 23f, y, 23f, cellH());
            case SMALL -> inside(mx, my, x - 16f, y, 16f, 15f);
            default -> inside(mx, my, x - 20f, y, 20f, 20f);
        };
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return MenuDraw.inside(mx, my, x, y, w, h);
    }

    private static int white(float alpha) {
        return MenuDraw.white(alpha);
    }

    private static void glass(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, float alpha) {
        MenuDraw.glass(ctx, x, y, w, h, radius, alpha);
    }

    /** Eased 0 to 1 while something is hovered or chosen. */
    private float warm(String key, boolean on) {
        float v = glow.getOrDefault(key, 0f);
        v += ((on ? 1f : 0f) - v) * ease;
        glow.put(key, v);
        return v;
    }

    /** Collects, filters and orders the tiles: pins first, then the chosen order. */
    private void arrange() {
        all = tiles();
        List<Tile> list = new ArrayList<>();
        String wanted = search.strip().toLowerCase(Locale.ROOT);
        for (Tile tile : all) {
            if (tile.key().equals("+") ? wanted.isEmpty() : wanted.isEmpty()
                    || tile.name().toLowerCase(Locale.ROOT).contains(wanted)
                    || tile.info().search().toLowerCase(Locale.ROOT).contains(wanted)) list.add(tile);
        }
        Comparator<Tile> order = sort().order();
        Comparator<Tile> ranked = Comparator.comparingInt(t -> t.key().equals("+") ? 0 : isPinned(t) ? 1 : 2);
        if (order != null) ranked = ranked.thenComparing(order);
        list.sort(ranked);
        tiles = list;
        if (keyboard >= tiles.size()) keyboard = tiles.size() - 1;
    }

    private static boolean isPinned(Tile tile) {
        return !tile.info().pin().isEmpty() && MenuStore.pinned(tile.info().pin());
    }

    private Sort sort() {
        List<Sort> sorts = sorts();
        return sorts.get(Math.clamp(MenuStore.sort(page), 0, sorts.size() - 1));
    }

    private boolean ownOrder() {
        return search.isBlank() && sort().order() == null;
    }

    /** A short message above the buttons. */
    protected void say(String text) {
        notice = text;
        noticeSince = System.nanoTime();
    }

    // ---- toolbar

    private static final float BAR_Y = 39f, BAR_H = 19f, SWITCH = 21f;

    private float switchX() {
        return vw - 18f - SWITCH * 4;
    }

    private float sortW() {
        float w = 0f;
        for (Sort s : sorts()) w = Math.max(w, RenderUtils.stringWidth(Msdf.Face.MEDIUM, s.label()) * .68f);
        return w + 26f;
    }

    private float sortX() {
        return switchX() - 5f - sortW();
    }

    private float searchW() {
        return Math.clamp(vw * .2f, 86f, 150f);
    }

    private float searchX() {
        return sortX() - 5f - searchW();
    }

    private void toolbar(GuiGraphicsExtractor ctx, double mx, double my, float intro) {
        boolean free = popup == null && !dragging;
        float x = searchX(), w = searchW(), mid = BAR_Y + BAR_H / 2f;
        glass(ctx, x, BAR_Y, w, BAR_H, BAR_H / 2f, intro);
        float lit = warm("#search", !search.isEmpty() || free && inside(mx, my, x, BAR_Y, w, BAR_H));
        if (Theme.background() == 0) {
            RenderUtils.border(ctx, x, BAR_Y, w, BAR_H, BAR_H / 2f, white((.14f + .22f * lit) * intro));
        } else if (lit > .02f) RenderUtils.border(ctx, x, BAR_Y, w, BAR_H, BAR_H / 2f,
                search.isEmpty() ? white(.34f * lit * intro) : Theme.withAlpha(Theme.accent(), .85f * lit * intro));
        RenderUtils.drawSearchIcon(ctx, x + 11f, mid, white((search.isEmpty() ? .55f : .95f) * intro));
        if (search.isEmpty()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, tr("Szukaj", "Search"), x + 20f, mid,
                    white(.48f * intro), .7f);
        } else {
            String shown = search;
            float room = w - 40f;
            while (shown.length() > 1 && RenderUtils.stringWidth(Msdf.Face.MEDIUM, shown) * .7f > room) {
                shown = shown.substring(shown.offsetByCodePoints(0, 1));
            }
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, shown, x + 20f, mid, white(intro), .7f);
            if ((System.currentTimeMillis() - typed) % 1000L < 550L) {
                RenderUtils.rounded(ctx, x + 21f + RenderUtils.stringWidth(Msdf.Face.MEDIUM, shown) * .7f, mid - 4.5f,
                        1f, 9f, .5f, white(.9f * intro));
            }
            RenderUtils.drawClearIcon(ctx, x + w - 11f, mid,
                    white((free && inside(mx, my, x + w - 20f, BAR_Y, 20f, BAR_H) ? 1f : .55f) * intro));
        }

        float sx = sortX(), sw = sortW();
        boolean overSort = free && inside(mx, my, sx, BAR_Y, sw, BAR_H);
        glass(ctx, sx, BAR_Y, sw, BAR_H, BAR_H / 2f, intro);
        float over = warm("#sort", overSort);
        if (over > .02f) RenderUtils.border(ctx, sx, BAR_Y, sw, BAR_H, BAR_H / 2f, white(.4f * over * intro));
        int ink = white((.6f + .4f * over) * intro);
        for (int i = 0; i < 3; i++) RenderUtils.rounded(ctx, sx + 9f, mid - 3.7f + i * 3f, 7.4f - i * 2.2f, 1.3f, .6f, ink);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, sort().label(), sx + 20f, mid, white((.8f + .2f * over) * intro), .68f);

        float vx = switchX();
        glass(ctx, vx, BAR_Y, SWITCH * 4, BAR_H, BAR_H / 2f, intro);
        float to = mode() * SWITCH;
        glider = glider < 0f ? to : glider + (to - glider) * ease;
        RenderUtils.rounded(ctx, vx + glider + 1.5f, BAR_Y + 1.5f, SWITCH - 3f, BAR_H - 3f, (BAR_H - 3f) / 2f,
                Theme.withAlpha(Theme.accent(), .55f * intro));
        String tip = overSort ? tr("Kolejność", "Order") : "";
        float tipX = sx + sw / 2f;
        for (int i = 0; i < 4; i++) {
            boolean here = free && inside(mx, my, vx + i * SWITCH, BAR_Y, SWITCH, BAR_H);
            float h = warm("#view" + i, here || i == mode());
            MenuDraw.layoutIcon(ctx, i, vx + (i + .5f) * SWITCH, mid, white((.5f + .5f * h) * intro));
            if (!here) continue;
            tipX = vx + (i + .5f) * SWITCH;
            tip = switch (i) {
                case LIST -> tr("Lista", "List");
                case CARDS -> tr("Karty", "Cards");
                case SMALL -> tr("Małe kafelki", "Small tiles");
                default -> tr("Kafelki", "Tiles");
            };
        }
        if (!tip.isEmpty()) tips.add(new Tip(tip, tipX, BAR_Y + BAR_H + 4f));
        if (free && (overSort || inside(mx, my, vx, BAR_Y, SWITCH * 4, BAR_H))) ctx.requestCursor(CursorTypes.POINTING_HAND);
        else if (free && inside(mx, my, x, BAR_Y, w, BAR_H)) ctx.requestCursor(CursorTypes.IBEAM);
    }

    private record Tip(String text, float x, float y) {}

    private final List<Tip> tips = new ArrayList<>();

    // ---- drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        int choice = MenuOptions.background().getIndex();
        MenuBackground.draw(ctx, width, height, choice);
        ctx.fill(0, 0, width, height, 0x42000000);
        ctx.nextStratum();
        ctx.blurBeforeThisStratum();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        layout();
        arrange();
        buttons = buttons();
        tips.clear();
        long now = System.nanoTime();
        float dt = Math.min(.1f, (now - last) / 1e9f);
        last = now;
        boolean animate = Theme.guiAnimations();
        ease = animate ? 1f - (float) Math.exp(-dt * 16f) : 1f;
        float intro = animate ? Math.min(1f, (now - opened) / 4e8f) : 1f;
        intro = 1f - (1f - intro) * (1f - intro) * (1f - intro);
        double mx = mouseX / scale, my = mouseY / scale;
        if (mouseX != lastMouseX || mouseY != lastMouseY) {
            if (lastMouseX >= 0) keyboard = -1;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
        }
        if (dragging) {
            // near the edges the page follows the dragged tile
            if (my < TOP + 14f) scrollTarget -= 260f * dt;
            if (my > vh - BOTTOM - 14f) scrollTarget += 260f * dt;
        }
        scrollTarget = Math.clamp(scrollTarget, 0f, maxScroll());
        scroll += (scrollTarget - scroll) * ease;
        settle();

        ctx.pose().pushMatrix();
        ctx.pose().scale(scale, scale);

        boolean free = popup == null && !dragging;
        header(ctx, mx, my, free, intro, animate);
        toolbar(ctx, mx, my, intro);

        int hover = !free || scrolling ? -1 : keyboard >= 0 ? keyboard : tileAt(mx, my);
        ctx.enableScissor(0, (int) TOP - 2, (int) Math.ceil(vw), (int) (vh - BOTTOM));
        Tile carried = null;
        for (int i = 0; i < tiles.size(); i++) {
            Tile tile = tiles.get(i);
            if (dragging && tile.key().equals(pressed)) {
                carried = tile;
                continue;
            }
            float[] at = places.get(tile.key());
            float y = at[1] - scroll;
            boolean chosen = i == hover || popup != null && popup.key().equals(tile.key());
            float up = warm(tile.key(), chosen);
            if (y > vh - BOTTOM + 4f || y + at[3] < TOP - 8f) continue;
            float in = Math.clamp(intro * 1.7f - (i % 14) * .05f, 0f, 1f);
            float down = warm("!" + tile.key(), tile.key().equals(pressed));
            cell(ctx, tile, at[0], y - up * (mode() == LIST ? 0f : 2.5f) + (1f - in) * 10f, at[2], at[3], in, up, down, mx, my);
        }
        ctx.disableScissor();
        if (tiles.isEmpty() && !search.isBlank()) {
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, tr("Nic nie pasuje do „" + search.strip() + "”", "Nothing matches \"" + search.strip() + "\""),
                    vw / 2f, vh / 2f - 6f, white(.85f * intro), .95f);
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, tr("Esc czyści wyszukiwanie", "Esc clears the search"),
                    vw / 2f, vh / 2f + 8f, white(.5f * intro), .74f);
        }
        if (hover >= 0) ctx.requestCursor(CursorTypes.POINTING_HAND);

        if (maxScroll() > 0) {
            boolean over = free && mx > vw - 14f && my > TOP && my < vh - BOTTOM;
            float wide = 2.5f + 1.8f * warm("#bar", over || scrolling);
            RenderUtils.rounded(ctx, vw - 6.5f - wide, barY(), wide, barH(), wide / 2f,
                    white((over || scrolling ? .6f : .35f) * intro));
        }
        footer(ctx, mx, my, free, intro);

        if (carried != null) {
            ctx.nextStratum();
            ctx.requestCursor(CursorTypes.RESIZE_ALL);
            if (Theme.background() != 0) RenderUtils.shadow(ctx, (float) (mx - dragX), (float) (my - dragY), cellW(), cellH(), 15f, 14, 0, .5f);
            cell(ctx, carried, (float) (mx - dragX), (float) (my - dragY), cellW(), cellH(), 1f, 1f, 0f, -1, -1);
        }
        hoverCard(ctx, hover, keyboard >= 0, dt);
        if (popup != null) drawPopup(ctx, mx, my);
        for (Tip tip : tips) {
            ctx.nextStratum();
            float w = RenderUtils.stringWidth(Msdf.Face.MEDIUM, tip.text()) * .66f + 14f;
            float x = Math.min(tip.x() - w / 2f, vw - w - 6f);
            MenuDraw.floating(ctx, x, tip.y(), w, 15f, 6f, 1f);
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, tip.text(), x + w / 2f, tip.y() + 7.5f, white(.95f), .66f);
        }

        ctx.pose().popMatrix();
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    /** Lets every tile glide to its place after a change of layout, order or search. */
    private void settle() {
        boolean jump = shapedWidth != vw || shapedHeight != vh || !Theme.guiAnimations();
        shapedWidth = vw;
        shapedHeight = vh;
        float w = cellW(), h = cellH();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < tiles.size(); i++) {
            String key = tiles.get(i).key();
            seen.add(key);
            float[] to = {tileX(i), tileY(i) + scroll, w, h};
            float[] at = places.get(key);
            if (at == null || jump) {
                places.put(key, to);
                continue;
            }
            for (int k = 0; k < 4; k++) at[k] += (to[k] - at[k]) * ease;
        }
        places.keySet().retainAll(seen);
    }

    private void header(GuiGraphicsExtractor ctx, double mx, double my, boolean free, float intro, boolean animate) {
        boolean overBack = free && inside(mx, my, 18, 18, 24, 24);
        float back = warm("#back", overBack);
        glass(ctx, 18, 18, 24, 24, 12, intro);
        if (back > .02f) RenderUtils.border(ctx, 18, 18, 24, 24, 12, white(.4f * back));
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "‹", 29.5f - back, 29.5f, white(intro), 1.35f);
        if (overBack) ctx.requestCursor(CursorTypes.POINTING_HAND);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, heading(), 51, 25, white(intro), 1.45f);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR,
                MenuText.fit(Msdf.Face.REGULAR, summary(), searchX() - 59f, .72f), 51, 40, white(.6f * intro), .72f);
        List<Chip> chips = chips();
        if (chips.isEmpty()) {
            GhostMark.draw(ctx, vw - 30, 21, 1, Theme.accent(), intro, animate);
            return;
        }
        float cx = chipsLeft(chips);
        for (int i = 0; i < chips.size(); i++) {
            Chip chip = chips.get(i);
            float w = chipWidth(chip);
            boolean over = free && inside(mx, my, cx, 13, w, 21);
            float lit = warm("#chip" + i, over);
            glass(ctx, cx, 13, w, 21, 10.5f, intro);
            if (lit > .02f) RenderUtils.border(ctx, cx, 13, w, 21, 10.5f, white(.4f * lit));
            chip.picture().draw(ctx, cx + 5, 17, 13, intro);
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, chip.label(), cx + 22, 23.5f,
                    white((.84f + .16f * lit) * intro), .72f);
            if (over) ctx.requestCursor(CursorTypes.POINTING_HAND);
            cx += w + 5f;
        }
    }

    private void footer(GuiGraphicsExtractor ctx, double mx, double my, boolean free, float intro) {
        float total = -8f;
        for (Button b : buttons) total += buttonWidth(b) + 8f;
        float bx = (vw - total) / 2f, by = vh - 32;
        for (int i = 0; i < buttons.size(); i++) {
            Button b = buttons.get(i);
            float w = buttonWidth(b);
            boolean over = free && inside(mx, my, bx, by, w, 21);
            float lit = warm("#button" + i, over);
            glass(ctx, bx, by, w, 21, 10.5f, intro);
            if (lit > .02f) RenderUtils.border(ctx, bx, by, w, 21, 10.5f, white(.4f * lit));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, b.label(), bx + w / 2f, by + 10.5f,
                    white((.8f + .2f * lit) * intro), .8f);
            if (over) ctx.requestCursor(CursorTypes.POINTING_HAND);
            bx += w + 8f;
        }
        float age = (System.nanoTime() - noticeSince) / 1e9f;
        if (!notice.isEmpty() && age < 1.9f) {
            float show = Math.clamp(Math.min(age / .16f, (1.9f - age) / .25f), 0f, 1f);
            float w = RenderUtils.stringWidth(Msdf.Face.MEDIUM, notice) * .76f + 32f;
            float x = (vw - w) / 2f, y = vh - 58f + (1f - show) * 5f;
            ctx.nextStratum();
            MenuDraw.floating(ctx, x, y, w, 19f, 9.5f, show);
            RenderUtils.lucide(ctx, Msdf.CHECK, x + 13f, y + 9.5f, 9f, Theme.withAlpha(ServerPings.GOOD, show));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, notice, x + 22f, y + 9.5f, white(show), .76f);
        }
    }

    private void cell(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float w, float h, float alpha, float up,
                      float down, double mx, double my) {
        // on the way between two layouts the contents fade, so nothing spills over the changing edge
        float change = Math.max(Math.abs(w - cellW()) / cellW(), Math.abs(h - cellH()) / cellH());
        float ink = alpha * Math.clamp(1f - change * 3f, 0f, 1f);
        float radius = Math.min(mode() == SMALL ? 13f : 15f, h / 2.8f);
        ctx.pose().pushMatrix();
        if (down > .01f) {
            float s = 1f - down * (mode() == LIST ? .012f : .035f);
            ctx.pose().translate(x + w / 2f, y + h / 2f);
            ctx.pose().scale(s, s);
            ctx.pose().translate(-x - w / 2f, -y - h / 2f);
        }
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, x, y, w, h, radius, up, up, alpha);
        } else {
            glass(ctx, x, y, w, h, radius, alpha);
        }
        if (Theme.background() != 0 && up > .02f) {
            RenderUtils.rounded(ctx, x, y, w, h, radius, white(.07f * up * alpha));
            RenderUtils.border(ctx, x, y, w, h, radius, Theme.withAlpha(Theme.accent(), .85f * up * alpha));
        }
        if (ink > .01f) {
            switch (mode()) {
                case LIST -> row(ctx, tile, x, y, w, h, ink, up, mx, my);
                case CARDS -> card(ctx, tile, x, y, w, h, ink, up, mx, my);
                default -> square(ctx, tile, x, y, w, ink, up, mx, my);
            }
        }
        ctx.pose().popMatrix();
    }

    private void picture(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float size, float alpha) {
        float cx = x + size / 2f, cy = y + size / 2f, radius = size * .24f;
        if (tile.icon() != null) {
            ImgSdf.draw(ctx, tile.icon(), x, y, size, size, radius, white(alpha));
            return;
        }
        RenderUtils.rounded(ctx, x, y, size, size, radius, white(.11f * alpha));
        if (tile.glyph() == -1) {
            float arm = size * .38f, thick = Math.max(1.6f, size * .057f);
            RenderUtils.rounded(ctx, cx - arm / 2f, cy - thick / 2f, arm, thick, thick / 2f, white(.9f * alpha));
            RenderUtils.rounded(ctx, cx - thick / 2f, cy - arm / 2f, thick, arm, thick / 2f, white(.9f * alpha));
        } else if (tile.glyph() != 0) {
            RenderUtils.lucide(ctx, tile.glyph(), cx, cy, size * .45f, white(.85f * alpha));
        } else {
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, letter(tile.name()), cx, cy, white(.9f * alpha), size * .0405f);
        }
    }

    static String letter(String name) {
        return name.isBlank() ? "?" : name.strip().substring(0, name.strip().offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }

    private void square(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float w, float alpha, float up,
                        double mx, double my) {
        boolean small = mode() == SMALL;
        float size = small ? 30f : 42f, cx = x + w / 2f;
        picture(ctx, tile, x + (w - size) / 2f, y + (small ? 7f : 10f), size, alpha);
        if (small) {
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, fit(tile.name(), w - 7f, .58f), cx, y + 46.5f, white(alpha), .58f);
        } else {
            boolean oneLine = tile.sub().isEmpty();
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, fit(tile.name(), w - 10f, .72f), cx,
                    y + (oneLine ? 67f : 62f), white(alpha), .72f);
            if (!oneLine) RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, fit(tile.sub(), w - 10f, .58f), cx, y + 72.5f,
                    white(.6f * alpha), .58f);
        }
        float corner = small ? 7.5f : 10.5f;
        if (tile.dot() != 0) MenuDraw.light(ctx, x + corner, y + corner, small ? 4f : 5f, tile.dot(), alpha);
        if (isPinned(tile)) {
            RenderUtils.lucide(ctx, Msdf.STAR_FILLED, x + corner + (tile.dot() != 0 ? 8.5f : .5f), y + corner,
                    small ? 6.5f : 8f, Theme.withAlpha(0xFFD966, alpha));
        }
        if (up > .3f && !tile.actions().isEmpty()) {
            float r = small ? 6.5f : 8f, bx = x + w - 3f - r, by = y + 3f + r;
            boolean over = inside(mx, my, x + w - r * 2.5f, y, r * 2.5f, r * 2.5f);
            RenderUtils.rounded(ctx, bx - r, by - r, r * 2f, r * 2f, r, Theme.withAlpha(0x0C0D11, (over ? .85f : .55f) * up));
            RenderUtils.lucide(ctx, Msdf.MORE, bx, by, r * 1.25f, white(up));
        }
    }

    private void more(GuiGraphicsExtractor ctx, Tile tile, float cx, float cy, float up, float alpha, boolean over) {
        if (tile.actions().isEmpty()) return;
        if (over) RenderUtils.rounded(ctx, cx - 8f, cy - 8f, 16f, 16f, 8f, white(.16f * alpha));
        RenderUtils.lucide(ctx, Msdf.MORE, cx, cy, 11f, white((over ? 1f : .38f + .42f * up) * alpha));
    }

    /** The name with the star of a pinned tile behind it. */
    private void name(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float room, float size, float alpha) {
        boolean pinned = isPinned(tile);
        String name = fit(tile.name(), room - (pinned ? 12f : 0f), size);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, name, x, y, white(alpha), size);
        if (pinned) RenderUtils.lucide(ctx, Msdf.STAR_FILLED, x + RenderUtils.stringWidth(Msdf.Face.MEDIUM, name) * size + 8f,
                y, 8f, Theme.withAlpha(0xFFD966, alpha));
    }

    private void about(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float room, int most, float alpha) {
        Info info = tile.info();
        if (info.about() == null || plainEmpty(info.about())) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, MenuText.fit(Msdf.Face.REGULAR, info.line(), room, .66f), x, y + 5f,
                    white(.6f * alpha), .66f);
            return;
        }
        List<FormattedCharSequence> lines = lines(info.about(), room, most);
        for (int i = 0; i < lines.size(); i++) MenuText.draw(ctx, lines.get(i), x, y + i * 7.6f, .75f, white(.7f * alpha));
    }

    private static boolean plainEmpty(Component text) {
        return text.getString().isBlank();
    }

    private List<FormattedCharSequence> lines(Component text, float room, int most) {
        Lettering ready = messages.get(text);
        if (ready == null || ready.room() != room || ready.most() != most) {
            if (messages.size() > 400) messages.clear();
            ready = new Lettering(room, most, MenuText.lines(text, room, .75f, most));
            messages.put(text, ready);
        }
        return ready.lines();
    }

    private static String crowd(Info info) {
        return info.players() < 0 ? "" : info.most() > 0
                ? MenuText.number(info.players()) + " / " + MenuText.number(info.most()) : MenuText.number(info.players());
    }

    private void row(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float w, float h, float alpha, float up,
                     double mx, double my) {
        Info info = tile.info();
        picture(ctx, tile, x + 6f, y + 6f, 30f, alpha);
        float tx = x + 45f, mid = y + h / 2f;
        if (tile.key().equals("+")) {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, tile.name(), tx, mid, white(alpha), .86f);
            return;
        }
        float right = x + w - 26f;
        boolean linked = info.ping() > -2;
        String crowd = crowd(info), side = crowd.isEmpty() ? info.side() : crowd;
        float column = Math.max(74f, Math.max(RenderUtils.stringWidth(Msdf.Face.MEDIUM, side) * .7f, linked ? 0f
                : RenderUtils.stringWidth(Msdf.Face.REGULAR, info.side()) * .66f)) + 10f;
        boolean text = info.about() != null && !plainEmpty(info.about()) || !info.line().isEmpty();
        name(ctx, tile, tx, text ? y + 11.5f : mid, right - column - tx, .84f, alpha);
        if (text) about(ctx, tile, tx, y + 19.5f, right - column - tx, 2, alpha);
        if (linked) {
            RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, side, right, y + 13f,
                    crowd.isEmpty() ? Theme.withAlpha(tile.dot() == 0 ? 0xFFFFFF : tile.dot(), .95f * alpha) : white(.92f * alpha), .7f);
            if (info.most() > 0) {
                float part = Math.clamp(info.players() / (float) info.most(), 0f, 1f);
                RenderUtils.rounded(ctx, right - 60f, y + 20f, 60f, 2.2f, 1.1f, white(.15f * alpha));
                if (part > .005f) RenderUtils.rounded(ctx, right - 60f, y + 20f, Math.max(2.2f, 60f * part), 2.2f, 1.1f,
                        Theme.withAlpha(Theme.accent(), .9f * alpha));
            }
            boolean off = tile.dot() == ServerPings.OFF;
            if (!off) {
                MenuDraw.bars(ctx, right, y + 34f, info.ping(), info.waiting(), tile.dot(), alpha);
                if (info.ping() >= 0) RenderUtils.textRight(ctx, Msdf.Face.REGULAR, info.ping() + " ms", right - 17f, y + 30.5f,
                        white(.6f * alpha), .64f);
            }
        } else {
            RenderUtils.textRight(ctx, Msdf.Face.REGULAR, info.side(), right, mid, white(.62f * alpha), .66f);
        }
        more(ctx, tile, x + w - 13f, mid, up, alpha, inside(mx, my, x + w - 23f, y, 23f, h));
    }

    private void card(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float w, float h, float alpha, float up,
                      double mx, double my) {
        Info info = tile.info();
        picture(ctx, tile, x + 8f, y + 8f, 36f, alpha);
        float tx = x + 52f;
        if (tile.key().equals("+")) {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, tile.name(), tx, y + 26f, white(alpha), .86f);
            return;
        }
        name(ctx, tile, tx, y + 14f, x + w - 22f - tx, .84f, alpha);
        about(ctx, tile, tx, y + 22.5f, x + w - 10f - tx, 2, alpha);
        float base = y + h - 11f;
        boolean linked = info.ping() > -2;
        String crowd = crowd(info);
        float left = x + 10f;
        if (tile.dot() != 0) {
            MenuDraw.light(ctx, left + 2f, base, 4.5f, tile.dot(), alpha);
            left += 9f;
        }
        String line = crowd.isEmpty() ? info.side() : crowd + Lang.t(" players");
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, fit(line, w - 70f, .66f), left, base, white(.68f * alpha), .66f);
        if (linked && tile.dot() != ServerPings.OFF) {
            float right = x + w - 11f;
            MenuDraw.bars(ctx, right, base + 3.6f, info.ping(), info.waiting(), tile.dot(), alpha);
            if (info.ping() >= 0) RenderUtils.textRight(ctx, Msdf.Face.REGULAR, info.ping() + " ms", right - 17f, base,
                    white(.6f * alpha), .64f);
        }
        more(ctx, tile, x + w - 12f, y + 12f, up, alpha, inside(mx, my, x + w - 20f, y, 20f, 20f));
    }

    /** Resting on a small tile for a moment shows everything known about it. */
    private void hoverCard(GuiGraphicsExtractor ctx, int hover, boolean byKeys, float dt) {
        Tile tile = hover < 0 || mode() == LIST || mode() == CARDS ? null : tiles.get(hover);
        if (tile == null || byKeys || pressed != null || tile.info().facts().isEmpty()) {
            resting = "";
            cardIn = 0f;
            return;
        }
        if (!tile.key().equals(resting)) {
            // moving on to a neighbour while a card is open shows the next one at once
            restingSince = cardIn > .5f ? 0L : System.nanoTime();
            resting = tile.key();
            cardIn = cardIn > .5f ? .5f : 0f;
        }
        if (restingSince != 0L && System.nanoTime() - restingSince < 420_000_000L) return;
        cardIn = Theme.guiAnimations() ? Math.min(1f, cardIn + dt * 7f) : 1f;

        resting(tile.key());
        Info info = tile.info();
        float w = 176f, room = w - 20f;
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (info.about() != null && !plainEmpty(info.about())) lines.addAll(lines(info.about(), room, 2));
        List<FormattedCharSequence> extra = new ArrayList<>();
        for (Component line : info.extra()) if (extra.size() < 5) extra.addAll(lines(line, room, 1));
        float h = 25f + (lines.isEmpty() ? 0f : lines.size() * 8f + 5f) + info.facts().size() * 10.5f
                + (extra.isEmpty() ? 0f : extra.size() * 8f + 6f) + 5f;
        float x = tileX(hover) + cellW() + 8f, y = tileY(hover) + 2f;
        if (x + w > vw - 8f) x = tileX(hover) - w - 8f;
        x = Math.clamp(x, 6f, Math.max(6f, vw - w - 6f));
        y = Math.clamp(y, 8f, Math.max(8f, vh - h - 8f)) + (1f - cardIn) * 4f;
        float a = cardIn * cardIn * (3f - 2f * cardIn);
        ctx.nextStratum();
        MenuDraw.floating(ctx, x, y, w, h, 12f, a);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, fit(tile.name(), room, .9f), x + 10f, y + 13.5f, white(a), .9f);
        float cy = y + 23f;
        for (FormattedCharSequence line : lines) {
            MenuText.draw(ctx, line, x + 10f, cy, .75f, white(.75f * a));
            cy += 8f;
        }
        if (!lines.isEmpty()) cy += 5f;
        for (String[] fact : info.facts()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, fact[0], x + 10f, cy + 4.5f, white(.5f * a), .66f);
            float left = RenderUtils.stringWidth(Msdf.Face.REGULAR, fact[0]) * .66f + 10f;
            RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, fit(fact[1], room - left, .66f), x + w - 10f, cy + 4.5f,
                    white(.92f * a), .66f);
            cy += 10.5f;
        }
        if (!extra.isEmpty()) {
            RenderUtils.hLine(ctx, x + 10f, cy + 1.5f, room, white(.12f * a));
            cy += 5f;
            for (FormattedCharSequence line : extra) {
                MenuText.draw(ctx, line, x + 10f, cy, .75f, white(.75f * a));
                cy += 8f;
            }
        }
    }

    // ---- the little menu

    private static final float ROW = 18f;

    private float popupW() {
        float w = 96f;
        for (Action a : popup.actions()) w = Math.max(w, RenderUtils.stringWidth(Msdf.Face.MEDIUM, a.label()) * .78f + 42f);
        return w;
    }

    private void drawPopup(GuiGraphicsExtractor ctx, double mx, double my) {
        popupIn += (1f - popupIn) * (Theme.guiAnimations() ? Math.min(1f, ease * 1.35f) : 1f);
        ctx.nextStratum();
        float w = popupW(), h = popup.actions().size() * ROW + 10f, a = Math.clamp(popupIn, 0f, 1f);
        ctx.pose().pushMatrix();
        float s = .9f + .1f * a;
        ctx.pose().translate(popupX + w / 2f, popupY);
        ctx.pose().scale(s, s);
        ctx.pose().translate(-popupX - w / 2f, -popupY);
        MenuDraw.floating(ctx, popupX, popupY, w, h, 11f, a);
        for (int i = 0; i < popup.actions().size(); i++) {
            Action action = popup.actions().get(i);
            float y = popupY + 5f + i * ROW;
            boolean over = inside(mx, my, popupX + 4, y, w - 8, ROW);
            if (over) {
                RenderUtils.rounded(ctx, popupX + 4, y, w - 8, ROW, 8f,
                        action.danger() ? Theme.withAlpha(0xFF6464, .2f * a) : white(.12f * a));
                ctx.requestCursor(CursorTypes.POINTING_HAND);
            }
            int ink = action.danger() ? Theme.withAlpha(0xFF7A7A, a) : white((over ? 1f : .84f) * a);
            if (action.icon() == -1) MenuDraw.pencil(ctx, popupX + 16f, y + ROW / 2f, ink);
            else if (action.icon() != 0) RenderUtils.lucide(ctx, action.icon(), popupX + 16f, y + ROW / 2f, 10f, ink);
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, action.label(), popupX + 27f, y + ROW / 2f, ink, .78f);
        }
        ctx.pose().popMatrix();
    }

    private void openPopup(Tile tile, float x, float y) {
        if (tile.actions().isEmpty()) return;
        List<Action> actions = new ArrayList<>(tile.actions());
        if (!tile.info().pin().isEmpty()) {
            boolean pinned = isPinned(tile);
            actions.add(1, new Action(pinned ? tr("Odepnij", "Unpin") : tr("Przypnij", "Pin"),
                    pinned ? Msdf.STAR_FILLED : Msdf.STAR, false, () -> MenuStore.togglePin(tile.info().pin())));
        }
        popup = new Tile(tile.key(), tile.name(), tile.sub(), tile.icon(), tile.glyph(), tile.dot(), tile.open(),
                actions, tile.info());
        popupIn = 0f;
        float h = actions.size() * ROW + 10f;
        popupX = Math.max(6f, Math.min(x, vw - popupW() - 6f));
        popupY = Math.max(8f, Math.min(y, vh - h - 6f));
    }

    private float buttonWidth(Button b) {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, b.label()) * .8f + 24f;
    }

    private static String fit(String text, float room, float size) {
        return MenuText.fit(Msdf.Face.MEDIUM, text, room, size);
    }

    // ---- input

    private float barH() {
        float track = vh - TOP - BOTTOM - 8;
        return Math.max(18f, track * track / (track + maxScroll()));
    }

    private float barY() {
        float track = vh - TOP - BOTTOM - 8;
        return TOP + 4 + (track - barH()) * (maxScroll() <= 0 ? 0 : scroll / maxScroll());
    }

    private void scrollTo(double my) {
        float track = vh - TOP - BOTTOM - 8;
        scrollTarget = Math.clamp((float) (my - TOP - 4 - barH() / 2f) / Math.max(1f, track - barH()), 0f, 1f) * maxScroll();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        layout();
        double mx = event.x() / scale, my = event.y() / scale;
        if (popup != null) {
            Tile tile = popup;
            float w = popupW();
            popup = null;
            int row = (int) Math.floor((my - popupY - 5f) / ROW);
            if (event.button() == 0 && mx >= popupX && mx < popupX + w && row >= 0 && row < tile.actions().size()) {
                MenuDraw.click();
                tile.actions().get(row).run().run();
            }
            return true;
        }
        if (event.button() == 0 && maxScroll() > 0 && mx > vw - 14f && my > TOP && my < vh - BOTTOM) {
            scrolling = true;
            scrollTo(my);
            return true;
        }
        int index = tileAt(mx, my);
        if (index >= 0) {
            Tile tile = tiles.get(index);
            if (event.button() == 1) {
                MenuDraw.click();
                openPopup(tile, (float) mx + 2f, (float) my + 2f);
            } else if (event.button() == 0 && overMore(mx, my, index)) {
                MenuDraw.click();
                openPopup(tile, tileX(index) + cellW() - 18f, tileY(index) + (mode() == LIST ? 30f : 18f));
            } else if (event.button() == 0) {
                // opens when let go, because the same press can also start a drag
                pressed = tile.key();
                pressX = mx;
                pressY = my;
                dragX = mx - tileX(index);
                dragY = my - tileY(index);
            }
            return true;
        }
        if (event.button() != 0) return super.mouseClicked(event, consumed);
        if (inside(mx, my, 18, 18, 24, 24)) {
            MenuDraw.click();
            onClose();
            return true;
        }
        if (inside(mx, my, searchX(), BAR_Y, searchW(), BAR_H)) {
            if (!search.isEmpty() && mx > searchX() + searchW() - 20f) {
                MenuDraw.click();
                search("");
            }
            return true;
        }
        if (inside(mx, my, sortX(), BAR_Y, sortW(), BAR_H)) {
            MenuDraw.click();
            MenuStore.sort(page, (Math.clamp(MenuStore.sort(page), 0, sorts().size() - 1) + 1) % sorts().size());
            return true;
        }
        if (inside(mx, my, switchX(), BAR_Y, SWITCH * 4, BAR_H)) {
            int to = Math.clamp((int) ((mx - switchX()) / SWITCH), 0, 3);
            if (to != mode()) {
                MenuDraw.click();
                MenuStore.layout(page, to);
                scrollTarget = 0f;
            }
            return true;
        }
        List<Chip> chips = chips();
        float cx = chipsLeft(chips);
        for (Chip chip : chips) {
            float w = chipWidth(chip);
            if (inside(mx, my, cx, 13, w, 21)) {
                MenuDraw.click();
                chip.run().run();
                return true;
            }
            cx += w + 5f;
        }
        float total = -8f;
        for (Button b : buttons) total += buttonWidth(b) + 8f;
        float bx = (vw - total) / 2f;
        for (Button b : buttons) {
            float w = buttonWidth(b);
            if (inside(mx, my, bx, vh - 32, w, 21)) {
                MenuDraw.click();
                b.run().run();
                return true;
            }
            bx += w + 8f;
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = event.x() / scale, my = event.y() / scale;
        if (scrolling) {
            scrollTo(my);
            return true;
        }
        if (pressed == null) return super.mouseDragged(event, dx, dy);
        int from = indexOf(pressed);
        if (!dragging && from >= 0 && ownOrder() && movable(tiles.get(from)) && Math.hypot(mx - pressX, my - pressY) > 5) {
            dragging = true;
        }
        if (dragging && from >= 0) {
            int to = tileAt(mx, my);
            if (to >= 0 && to != from && movable(tiles.get(to)) && isPinned(tiles.get(to)) == isPinned(tiles.get(from))) {
                move(pressed, tiles.get(to).key());
                arrange();
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scrolling = false;
        String key = pressed;
        pressed = null;
        if (key == null) return super.mouseReleased(event);
        double mx = event.x() / scale, my = event.y() / scale;
        if (dragging) {
            dragging = false;
            // the tile glides from the pointer into its place
            places.put(key, new float[]{(float) (mx - dragX), (float) (my - dragY) + scroll, cellW(), cellH()});
            moved();
            return true;
        }
        int index = tileAt(mx, my);
        if (index >= 0 && tiles.get(index).key().equals(key)) {
            MenuDraw.click();
            tiles.get(index).open().run();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        popup = null;
        scrollTarget = Math.clamp(scrollTarget - (float) sy * 36f, 0f, maxScroll());
        return true;
    }

    private void search(String text) {
        search = text.length() > 60 ? text.substring(0, 60) : text;
        typed = System.currentTimeMillis();
        keyboard = -1;
        scrollTarget = 0f;
        popup = null;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!event.isAllowedChatCharacter() || dragging) return false;
        // a space alone would open an empty search
        if (search.isEmpty() && Character.isWhitespace(event.codepoint())) return true;
        search(search + event.codepointAsString());
        return true;
    }

    private void reveal(int index) {
        keyboard = Math.clamp(index, 0, tiles.size() - 1);
        float y = TOP + 4f + (keyboard / columns()) * (cellH() + gap());
        scrollTarget = Math.clamp(scrollTarget, y + cellH() + 4f - (vh - BOTTOM), y - TOP - 4f);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_ESCAPE && (popup != null || !search.isEmpty())) {
            if (popup == null) search("");
            popup = null;
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search(event.hasControlDown() ? "" : search.substring(0, search.offsetByCodePoints(search.length(), -1)));
            return true;
        }
        if (event.isPaste()) {
            String text = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (text != null && !text.isBlank()) search(search + text.strip().replaceAll("\\s+", " "));
            return true;
        }
        if (key == GLFW.GLFW_KEY_F5) {
            refresh();
            return true;
        }
        int step = switch (key) {
            case GLFW.GLFW_KEY_RIGHT -> 1;
            case GLFW.GLFW_KEY_TAB -> event.hasShiftDown() ? -1 : 1;
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_DOWN -> columns();
            case GLFW.GLFW_KEY_UP -> -columns();
            case GLFW.GLFW_KEY_PAGE_DOWN -> columns() * 3;
            case GLFW.GLFW_KEY_PAGE_UP -> -columns() * 3;
            case GLFW.GLFW_KEY_HOME -> -tiles.size();
            case GLFW.GLFW_KEY_END -> tiles.size();
            default -> 0;
        };
        if (step != 0 && !tiles.isEmpty()) {
            reveal(keyboard < 0 && Math.abs(step) < tiles.size() ? 0 : keyboard + step);
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !tiles.isEmpty()) {
            // after a search Enter takes the first match
            int index = keyboard >= 0 ? keyboard : search.isBlank() ? -1 : 0;
            if (index >= 0) {
                MenuDraw.click();
                tiles.get(index).open().run();
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_DELETE && keyboard >= 0) {
            for (Action action : tiles.get(keyboard).actions()) {
                if (!action.danger()) continue;
                MenuDraw.click();
                action.run().run();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Words for the menu's lists, shared so both pages sound alike. */
    protected static List<Action> actions(Action... list) {
        return new ArrayList<>(Arrays.asList(list));
    }
}
