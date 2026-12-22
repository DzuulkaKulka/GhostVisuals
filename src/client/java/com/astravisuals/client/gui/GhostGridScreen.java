package com.astravisuals.client.gui;

import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.astravisuals.client.module.modules.visuals.MainMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** A Ghost menu page made of square tiles: an icon and a short name each. */
public abstract class GhostGridScreen extends Screen {

    private static final float TILE = 82f, GAP = 10f, TOP = 82f, BOTTOM = 44f;

    /** One line of a tile's little menu. */
    protected record Action(String label, boolean danger, Runnable run) {}

    /**
     * @param icon  picture of the world or server, null to show the glyph or the first letter
     * @param glyph lucide code point, 0 for the letter and -1 for a plus
     * @param dot   small status light in the corner, 0 for none
     */
    protected record Tile(String key, String name, String sub, Identifier icon, int glyph, int dot,
                          Runnable open, List<Action> actions) {}

    protected record Button(String label, Runnable run) {}

    /** Draws a small picture inside a chip. */
    protected interface Picture {
        void draw(GuiGraphicsExtractor ctx, float x, float y, float size, float alpha);
    }

    /** A small pill in the top right corner, next to the heading. */
    protected record Chip(String label, Picture picture, Runnable run) {}

    protected final Screen parent;
    protected boolean polish;

    private List<Tile> tiles = List.of();
    private List<Button> buttons = List.of();
    private float scroll, scrollTarget;
    private final java.util.Map<String, Float> lift = new java.util.HashMap<>();
    private int keyboard = -1;
    private String query = "";
    private boolean searching, alphabetical;
    private int resultCount;

    private void resetSelection() {
        keyboard = -1;
        scroll = scrollTarget = 0;
        popup = null;
    }

    private List<Tile> visibleTiles(List<Tile> source) {
        String needle = query.strip().toLowerCase(java.util.Locale.ROOT);
        List<Tile> results = new ArrayList<>();
        Tile add = null;
        for (Tile tile : source) {
            if (tile.glyph() == -1) { add = tile; continue; }
            if (needle.isEmpty() || tile.name().toLowerCase(java.util.Locale.ROOT).contains(needle)
                    || tile.key().toLowerCase(java.util.Locale.ROOT).contains(needle)) results.add(tile);
        }
        if (alphabetical) results.sort(java.util.Comparator.comparing(Tile::name, String.CASE_INSENSITIVE_ORDER));
        resultCount = results.size();
        if (add != null && needle.isEmpty()) results.add(add);
        return results;
    }

    private void toolbar(GuiGraphicsExtractor ctx, double mx, double my, float a) {
        float x = vw / 2 - 137;
        boolean over = inside(mx, my, x, 52, 200, 21);
        glass(ctx, x, 52, 200, 21, 10.5f, a);
        RenderUtils.border(ctx, x, 52, 200, 21, 10.5f, searching ? Theme.accent(.85f*a) : white((over?.36f:.13f)*a));
        RenderUtils.lucide(ctx, Msdf.KEYBOARD, x+13, 62.5f, 11, white(.75f*a));
        String hint = tr("Wpisz, aby wyszuka?", "Type to search");
        String label = query.isEmpty() ? hint : fit(query, 141, .78f);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, label, x+25, 62.5f, white((query.isEmpty()?.64f:1f)*a), .78f);
        if (!query.isEmpty()) RenderUtils.lucide(ctx, Msdf.CROSS, x+188, 62.5f, 10, white(a));
        else RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, Integer.toString(resultCount), x+189, 62.5f, white(.75f*a), .74f);
        glass(ctx, x+206, 52, 68, 21, 10.5f, a);
        if (alphabetical || inside(mx,my,x+206,52,68,21))
            RenderUtils.border(ctx,x+206,52,68,21,10.5f,Theme.accent(.65f*a));
        RenderUtils.textCenteredX(ctx,Msdf.Face.MEDIUM,alphabetical ? "A - Z" : tr("Domy?lne","Default"),x+240,62.5f,white(a),.75f);
        if (tiles.isEmpty() && !query.isBlank())
            RenderUtils.textCenteredX(ctx,Msdf.Face.MEDIUM,tr("Brak wynik?w","No matches"),vw/2,(TOP+vh-BOTTOM)/2,white(.8f*a),1f);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        if (popup != null || !event.isAllowedChatCharacter()) return false;
        if (query.length() < 64) {
            searching = true;
            query += event.codepointAsString();
            resetSelection();
            tiles = visibleTiles(tiles());
        }
        return true;
    }
    private int lastMouseX = -1, lastMouseY = -1;
    private Tile popup;
    private float popupX, popupY;
    private long last = System.nanoTime();
    private final long opened = System.nanoTime();
    private float scale = 1f, vw, vh;

    protected GhostGridScreen(Screen parent, String title) {
        super(Component.literal(title));
        this.parent = parent;
    }

    protected abstract String heading();

    /** Shown under the heading. */
    protected abstract String summary();

    protected abstract List<Tile> tiles();

    protected abstract List<Button> buttons();

    protected List<Chip> chips() {
        return List.of();
    }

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
        polish = Minecraft.getInstance().options.languageCode.startsWith("pl");
        popup = null;
    }

    private void layout() {
        scale = Math.min(1f, Math.min(height / 240f, width / 420f));
        vw = width / scale;
        vh = height / scale;
    }

    private int columns() {
        int fit = (int) Math.floor((vw - 60f + GAP) / (TILE + GAP));
        return Math.clamp(Math.min(fit, tiles.size()), 1, 7);
    }

    private float gridLeft() {
        return (vw - (columns() * (TILE + GAP) - GAP)) / 2f;
    }

    private float maxScroll() {
        int rows = (tiles.size() + columns() - 1) / columns();
        return Math.max(0f, rows * (TILE + GAP) - GAP + 8f - (vh - TOP - BOTTOM));
    }

    private float tileX(int i) {
        return gridLeft() + (i % columns()) * (TILE + GAP);
    }

    private float tileY(int i) {
        return TOP + 4f + (i / columns()) * (TILE + GAP) - scroll;
    }

    private int tileAt(double mx, double my) {
        if (my < TOP || my >= vh - BOTTOM) return -1;
        for (int i = 0; i < tiles.size(); i++) {
            if (inside(mx, my, tileX(i), tileY(i), TILE, TILE)) return i;
        }
        return -1;
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int white(float alpha) {
        return Theme.withAlpha(0xFFFFFF, alpha);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        int choice = 0;
        for (Module m : ModuleManager.getInstance().getModules()) {
            if (m instanceof MainMenu menu) choice = menu.background().getIndex();
        }
        MenuBackground.draw(ctx, width, height, choice, false);
        ctx.fill(0, 0, width, height, 0x42000000);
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
            RenderUtils.border(ctx, x, y, w, h, radius, white(.10f * alpha));
        } else {
            RenderUtils.rounded(ctx, x, y, w, h, radius, Theme.withAlpha(0x101116, .62f * alpha));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        layout();
        tiles = visibleTiles(tiles());
        if (keyboard >= tiles.size()) keyboard = -1;
        buttons = buttons();
        long now = System.nanoTime();
        float dt = Math.min(.1f, (now - last) / 1e9f);
        last = now;
        boolean animate = Theme.guiAnimations();
        float ease = animate ? 1f - (float) Math.exp(-dt * 16f) : 1f;
        float intro = animate ? Math.min(1f, (now - opened) / 4e8f) : 1f;
        intro = 1f - (1f - intro) * (1f - intro) * (1f - intro);
        double mx = mouseX / scale, my = mouseY / scale;
        if (mouseX != lastMouseX || mouseY != lastMouseY) {
            if (lastMouseX >= 0) keyboard = -1;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
        }
        scrollTarget = Math.clamp(scrollTarget, 0f, maxScroll());
        scroll += (scrollTarget - scroll) * ease;

        ctx.pose().pushMatrix();
        ctx.pose().scale(scale, scale);

        boolean overBack = popup == null && inside(mx, my, 18, 18, 24, 24);
        glass(ctx, 18, 18, 24, 24, 12, intro);
        if (overBack) RenderUtils.border(ctx, 18, 18, 24, 24, 12, white(.4f));
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "‹", 29.5f, 29.5f, white(intro), 1.35f);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, heading(), 51, 25, white(intro), 1.45f);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, summary(), 51, 39, white(.55f * intro), .72f);
        List<Chip> chips = chips();
        if (chips.isEmpty()) {
            AstraMark.draw(ctx, vw - 30, 30, 1, Theme.accent(), intro, animate);
        } else {
            float cx = chipsLeft(chips);
            for (Chip chip : chips) {
                float w = chipWidth(chip);
                boolean over = popup == null && inside(mx, my, cx, 13, w, 21);
                glass(ctx, cx, 13, w, 21, 10.5f, intro);
                if (over) RenderUtils.border(ctx, cx, 13, w, 21, 10.5f, white(.4f));
                chip.picture().draw(ctx, cx + 5, 17, 13, intro);
                RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, chip.label(), cx + 22, 23.5f,
                        white((over ? 1f : .84f) * intro), .72f);
                cx += w + 5f;
            }
        }

        toolbar(ctx, mx, my, intro);
        int hover = popup != null ? -1 : keyboard >= 0 ? keyboard : tileAt(mx, my);
        ctx.enableScissor(0, (int) TOP - 2, (int) Math.ceil(vw), (int) (vh - BOTTOM));
        for (int i = 0; i < tiles.size(); i++) {
            Tile tile = tiles.get(i);
            float x = tileX(i), y = tileY(i);
            if (y > vh - BOTTOM || y + TILE < TOP - 4) continue;
            float in = Math.clamp(intro * 1.7f - (i % 14) * .05f, 0f, 1f);
            boolean selected = i == hover || popup != null && popup.key().equals(tile.key());
            float up = lift.getOrDefault(tile.key(), 0f);
            up += ((selected ? 1f : 0f) - up) * ease;
            lift.put(tile.key(), up);
            drawTile(ctx, tile, x, y - up * 2.5f + (1f - in) * 10f, in, up, mx, my);
        }
        ctx.disableScissor();

        if (maxScroll() > 0) {
            float track = vh - TOP - BOTTOM - 8;
            float bar = Math.max(18f, track * track / (track + maxScroll()));
            RenderUtils.rounded(ctx, vw - 9, TOP + 4 + (track - bar) * (scroll / maxScroll()), 2.5f, bar, 1.2f,
                    white(.35f * intro));
        }

        float total = -8f;
        for (Button b : buttons) total += buttonWidth(b) + 8f;
        float bx = (vw - total) / 2f, by = vh - 32;
        for (Button b : buttons) {
            float w = buttonWidth(b);
            boolean over = popup == null && inside(mx, my, bx, by, w, 21);
            glass(ctx, bx, by, w, 21, 10.5f, intro);
            if (over) RenderUtils.border(ctx, bx, by, w, 21, 10.5f, white(.4f));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, b.label(), bx + w / 2f, by + 10.5f,
                    white((over ? 1f : .8f) * intro), .8f);
            bx += w + 8f;
        }

        if (popup != null) drawPopup(ctx, mx, my);

        ctx.pose().popMatrix();
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private void drawTile(GuiGraphicsExtractor ctx, Tile tile, float x, float y, float alpha, float up,
                          double mx, double my) {
        RenderUtils.rounded(ctx, x, y+2+up, TILE, TILE, 15f, Theme.withAlpha(0x040610, .28f*alpha));
        glass(ctx, x, y, TILE, TILE, 15f, alpha);
        RenderUtils.rounded(ctx,x,y,TILE,TILE,15f,Theme.withAlpha(0x090B18,.20f*alpha));
        if (tile.glyph() == -1) RenderUtils.border(ctx,x,y,TILE,TILE,15f,Theme.accent(.42f*alpha));
        if (up > .02f) {
            RenderUtils.rounded(ctx, x, y, TILE, TILE, 15f, white(.07f * up * alpha));
            RenderUtils.border(ctx, x, y, TILE, TILE, 15f, Theme.withAlpha(Theme.accent(), .85f * up * alpha));
        }
        float size = 40f + 4f*up, ix = x + (TILE - size) / 2f, iy = y + 31f - size/2;
        RenderUtils.rounded(ctx,ix-1,iy-1,size+2,size+2,11f,Theme.accent((.13f+.18f*up)*alpha));
        float cx = x + TILE / 2f, cy = iy + size / 2f;
        if (tile.icon() != null) {
            ImgSdf.draw(ctx, tile.icon(), ix, iy, size, size, 10f, white(alpha));
        } else {
            RenderUtils.rounded(ctx, ix, iy, size, size, 10f, white(.11f * alpha));
            if (tile.glyph() == -1) {
                RenderUtils.rounded(ctx, cx - 8f, cy - 1.2f, 16f, 2.4f, 1.2f, white(.9f * alpha));
                RenderUtils.rounded(ctx, cx - 1.2f, cy - 8f, 2.4f, 16f, 1.2f, white(.9f * alpha));
            } else if (tile.glyph() != 0) {
                RenderUtils.lucide(ctx, tile.glyph(), cx, cy, 19f, white(.85f * alpha));
            } else {
                String letter = tile.name().isEmpty() ? "?"
                        : tile.name().substring(0, tile.name().offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
                RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, letter, cx, cy, white(.9f * alpha), 1.7f);
            }
        }
        boolean oneLine = tile.sub().isEmpty();
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, fit(tile.name(), TILE - 10f, .72f), cx,
                y + (oneLine ? 67f : 62f), white(alpha), .72f);
        if (!oneLine) {
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, fit(tile.sub(), TILE - 10f, .58f), cx, y + 72.5f,
                    white(.82f * alpha), .58f);
        }
        if (tile.dot() != 0) {
            RenderUtils.rounded(ctx, x + 6f, y + 6f, 9f, 9f, 4.5f, Theme.withAlpha(tile.dot(), .22f*alpha));
            RenderUtils.rounded(ctx, x + 8f, y + 8f, 5f, 5f, 2.5f, Theme.withAlpha(tile.dot(), alpha));
        }
        if (up > .3f && !tile.actions().isEmpty()) {
            boolean over = inside(mx, my, x + TILE - 19f, y + 3f, 16f, 16f);
            RenderUtils.rounded(ctx, x + TILE - 19f, y + 3f, 16f, 16f, 8f,
                    Theme.withAlpha(0x0C0D11, (over ? .85f : .55f) * up));
            RenderUtils.lucide(ctx, Msdf.MORE, x + TILE - 11f, y + 11f, 10f, white(up));
        }
    }

    private static final float POPUP_W = 108f, ROW = 18f;

    private void drawPopup(GuiGraphicsExtractor ctx, double mx, double my) {
        ctx.nextStratum();
        float h = popup.actions().size() * ROW + 10f;
        RenderUtils.rounded(ctx, popupX, popupY, POPUP_W, h, 11f, Theme.withAlpha(0x0E0F14, .93f));
        RenderUtils.border(ctx, popupX, popupY, POPUP_W, h, 11f, white(.18f));
        for (int i = 0; i < popup.actions().size(); i++) {
            Action a = popup.actions().get(i);
            float y = popupY + 5f + i * ROW;
            boolean over = inside(mx, my, popupX + 4, y, POPUP_W - 8, ROW);
            if (over) RenderUtils.rounded(ctx, popupX + 4, y, POPUP_W - 8, ROW, 8f, white(.12f));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, a.label(), popupX + 12, y + ROW / 2f,
                    a.danger() ? Theme.withAlpha(0xFF7A7A, 1f) : white(over ? 1f : .84f), .78f);
        }
    }

    private void openPopup(Tile tile, int index) {
        if (tile.actions().isEmpty()) return;
        popup = tile;
        float h = tile.actions().size() * ROW + 10f;
        popupX = Math.min(tileX(index) + TILE - 18f, vw - POPUP_W - 6f);
        popupY = Math.min(Math.max(TOP, tileY(index) + 16f), vh - h - 6f);
    }

    private float buttonWidth(Button b) {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, b.label()) * .8f + 24f;
    }

    private static String fit(String text, float room, float size) {
        if (RenderUtils.stringWidth(Msdf.Face.MEDIUM, text) * size <= room) return text;
        int n = text.length();
        while (n > 1 && RenderUtils.stringWidth(Msdf.Face.MEDIUM, text.substring(0, n) + "…") * size > room) n = text.offsetByCodePoints(n, -1);
        return text.substring(0, n).stripTrailing() + "…";
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        layout();
        double mx = event.x() / scale, my = event.y() / scale;
        if (popup != null) {
            Tile tile = popup;
            popup = null;
            int row = (int) Math.floor((my - popupY - 5f) / ROW);
            if (event.button() == 0 && mx >= popupX && mx < popupX + POPUP_W && row >= 0 && row < tile.actions().size()) {
                click();
                tile.actions().get(row).run().run();
            }
            return true;
        }
        float start = vw / 2 - 137;
        searching = inside(mx, my, start, 52, 200, 21);
        if (event.button() == 0 && (searching || inside(mx,my,start+206,52,68,21))) {
            if (!searching) alphabetical = !alphabetical;
            else if (mx > start+176) query = "";
            resetSelection();
            tiles = visibleTiles(tiles());
            return true;
        }
        int index = tileAt(mx, my);
        if (index >= 0) {
            Tile tile = tiles.get(index);
            boolean more = inside(mx, my, tileX(index) + TILE - 19f, tileY(index) + .5f, 16f, 18f)
                    && !tile.actions().isEmpty();
            if (event.button() == 1 || event.button() == 0 && more) {
                click();
                openPopup(tile, index);
            } else if (event.button() == 0) {
                click();
                tile.open().run();
            }
            return true;
        }
        if (event.button() == 0) {
            if (inside(mx, my, 18, 18, 24, 24)) {
                click();
                onClose();
                return true;
            }
            List<Chip> chips = chips();
            float cx = chipsLeft(chips);
            for (Chip chip : chips) {
                float w = chipWidth(chip);
                if (inside(mx, my, cx, 13, w, 21)) {
                    click();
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
                    click();
                    b.run().run();
                    return true;
                }
                bx += w + 8f;
            }
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        popup = null;
        scrollTarget = Math.clamp(scrollTarget - (float) sy * 36f, 0f, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_ESCAPE && popup != null) {
            popup = null;
            return true;
        }
        if (popup != null) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE && (searching || !query.isEmpty())
                || key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = key == GLFW.GLFW_KEY_ESCAPE ? "" : query.substring(0, query.offsetByCodePoints(query.length(), -1));
            searching = key != GLFW.GLFW_KEY_ESCAPE;
            resetSelection();
            tiles = visibleTiles(tiles());
            return true;
        }
        if (keyboard < 0 && !query.isBlank() && resultCount == 1
                && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) keyboard = 0;
        int step = switch (key) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_TAB -> 1;
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_DOWN -> columns();
            case GLFW.GLFW_KEY_UP -> -columns();
            default -> 0;
        };
        if (step != 0 && !tiles.isEmpty()) {
            keyboard = keyboard < 0 ? 0 : Math.clamp(keyboard + step, 0, tiles.size() - 1);
            float y = TOP + 4f + (keyboard / columns()) * (TILE + GAP);
            scrollTarget = Math.clamp(scrollTarget, y + TILE + 4f - (vh - BOTTOM), y - TOP - 4f);
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && keyboard >= 0 && keyboard < tiles.size()) {
            click();
            tiles.get(keyboard).open().run();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Words for the menu's lists, shared so both pages sound alike. */
    protected static List<Action> actions(Action... list) {
        return new ArrayList<>(List.of(list));
    }
}
