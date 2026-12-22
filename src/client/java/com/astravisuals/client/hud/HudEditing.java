package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Animation;
import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import com.astravisuals.client.module.setting.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interactive editing of the HUD (drag, merge, detach, scale, options menu).
 * Used by the layout editor screen.
 */
public final class HudEditing {

    private static final float SNAP = 5f;
    private static final float MIN_SCALE = 0.10f;
    private static final float MAX_SCALE = 2.00f;
    private static final int INK = 0xFFE6E8EB;
    private static final int MUTED = 0xFF8B9099;

    private float rowHeight = 18f;
    private static final float MENU_W = 166f;
    private static final float SLIDER_H = 46f;
    private boolean sliding;

    private HudManager hud() {
        return HudManager.get();
    }

    public HudManager.Drag drag;
    private HudElement hovered;

    private HudElement menuTarget;
    private boolean adding;
    private float addX, addY;
    private float menuX;
    private float menuY;
    private final List<String> menuItems = new ArrayList<>();
    private final List<Setting> menuOptions = new ArrayList<>();
    private final Animation menuA = new Animation(0f);
    private boolean menuOpen;

    private final Map<String, Animation> anims = new HashMap<>();

    private float anim(String id, boolean on, float dt) {
        return anims.computeIfAbsent(id, k -> new Animation(0f)).update(on ? 1f : 0f, dt, 22f);
    }

    public boolean menuOpen() {
        return menuOpen;
    }

    public void closeMenu() {
        menuOpen = false;
    }

    public void cancel() {
        drag = null;
        sliding = false;
        menuOpen = false;
    }

    // ═════════════════════════════════════════════════════════════════
    // Overlay
    // ═════════════════════════════════════════════════════════════════

    public void renderOverlay(GuiGraphicsExtractor ctx, int sw, int sh, int mx, int my, float dt, float open) {
        HudManager h = HudManager.get();
        if (h == null) return;

        hovered = drag != null ? drag.element : h.elementAt(mx, my);
        InfoHost.RowRect rowHover = drag == null && !menuOpen ? h.rowAt(mx, my) : null;

        for (HudElement e : h.elements()) {
            if (!e.isShown()) continue;
            if (e instanceof RowElement r && r.dock != null) continue;
            if (e.w <= 0f) continue;
            boolean active = e == hovered;
            boolean dropTarget = drag != null && drag.dockTarget == e;
            float v = anim("o" + e.id, active || dropTarget, dt);
            int color = dropTarget ? Theme.accent(0.95f) : Theme.mix(0x26FFFFFF, Theme.accent(0.75f), v);
            RenderUtils.border(ctx, e.dx - 2f, e.dy - 2f, e.sw() + 4f, e.sh() + 4f, 7f,
                    Theme.mulAlpha(color, open), dropTarget ? 1.4f : 1f);

            if (active || dropTarget) {
                String label = dropTarget ? (drag.dockHorizontal == null ? "Release to merge"
                        : drag.dockHorizontal ? "Release: left to right" : "Release: top to bottom")
                        : e.name + (Math.abs(e.scale - 1f) > 0.005f ? "  " + Math.round(e.scale * 100f) + "%" : "");
                float lw = HudStyle.width(Msdf.Face.MEDIUM, label, 7f);
                float ly = e.dy - 14f < 4f ? e.dy + e.sh() + 5f : e.dy - 12f;
                HudStyle.surface(ctx, e.dx - 2f, ly, lw + 10f, 10f, 4f, HudStyle.PANEL, open);
                HudStyle.text(ctx, Msdf.Face.MEDIUM, label, e.dx + 3f, ly + 5f, Theme.mulAlpha(INK, open), 7f);
            }
        }

        if (rowHover != null) {
            RenderUtils.rounded(ctx, rowHover.x() + 2f, rowHover.y(), rowHover.w() - 4f, rowHover.h(), 3f,
                    Theme.withAlpha(0xFFFFFFFF, 0.10f));
            String tip = "Click to detach";
            float tw = HudStyle.width(Msdf.Face.MEDIUM, tip, 7f);
            float ty = rowHover.y() + rowHover.h() + 3f;
            HudStyle.surface(ctx, rowHover.x(), ty, tw + 10f, 10f, 4f, HudStyle.PANEL, open);
            HudStyle.text(ctx, Msdf.Face.MEDIUM, tip, rowHover.x() + 5f, ty + 5f, INK, 7f);
        }

        if (drag != null) {
            if (drag.guideX) RenderUtils.vLine(ctx, drag.guideXPos, 0f, sh, Theme.accent(0.55f));
            if (drag.guideY) RenderUtils.hLine(ctx, 0f, drag.guideYPos, sw, Theme.accent(0.55f));
        }

        drawMenu(ctx, sw, sh, mx, my, dt);
    }

    // ── Menu ──────────────────────────────────────────────────────────

    private void openMenu(HudElement e, float x, float y, int sw, int sh) {
        adding = false;
        menuTarget = e;
        menuItems.clear();
        menuOptions.clear();
        menuOptions.addAll(e.options);
        if (e instanceof RowElement r && r.dock != null) menuItems.add("Detach");
        menuItems.add("Hide");
        menuItems.add("Reset position");
        rowHeight = Math.clamp((sh - SLIDER_H - 25f) / (menuOptions.size()+menuItems.size()), 10f, 19f);
        menuX = Math.clamp(x, 6f, Math.max(6f, sw-MENU_W-6f));
        menuY = Math.clamp(y, 6f, Math.max(6f, sh-menuHeight()-6f));
        menuOpen = true;
    }

    /** Options visible right now; hidden sub-options take no space. */
    private List<Setting> shownOptions() {
        return menuOptions.stream().filter(Setting::isShown).toList();
    }

    private float menuHeight() {
        float h = SLIDER_H + (shownOptions().size() + menuItems.size()) * rowHeight + 8f;
        if (!menuOptions.isEmpty() && !menuItems.isEmpty()) h += 5f;
        return h;
    }

    private static String optionValue(Setting s) {
        if (s instanceof BooleanSetting b) return b.get() ? "On" : "Off";
        if (s instanceof ModeSetting m) return m.get();
        if (s instanceof NumberSetting n) return n.display();
        return "";
    }

    private static void cycleOption(Setting s) {
        if (s instanceof BooleanSetting b) b.toggle();
        else if (s instanceof ModeSetting m) m.cycle(1);
        else if (s instanceof NumberSetting n) {
            float next = n.get() + stepOf(n);
            n.set(next > maxOf(n) + 1e-4f ? minOf(n) : next);
        }
    }

    private static float stepOf(NumberSetting n) {
        return n.stepValue();
    }

    private static float minOf(NumberSetting n) {
        return n.minValue();
    }

    private static float maxOf(NumberSetting n) {
        return n.maxValue();
    }

    private static final float TILE = 20f, GAP = 3f;
    private float tileWidth;
    private int columns;
    private float tileX(int i) { return menuX + (i % columns)*(tileWidth+GAP); }
    private float tileY(int i) { return menuY + (i / columns)*(TILE+GAP); }
    private boolean overTile(int i, double x, double y) {
        return x >= tileX(i) && x < tileX(i)+tileWidth && y >= tileY(i) && y < tileY(i)+TILE;
    }

    private void drawPicker(GuiGraphicsExtractor ctx, int mx, int my, float dt, float p) {
        for (int i=0; i<menuItems.size(); i++) {
            String name = menuItems.get(i);
            float hover = anim("pick:"+name, menuOpen && overTile(i,mx,my), dt);
            float x = tileX(i), y = tileY(i);
            int icon = switch (name) {
                case "Potion Effects" -> Msdf.SPARKLES;
                case "Cooldowns" -> Msdf.CLOCK;
                case "Keystrokes" -> Msdf.KEYBOARD;
                case "FPS" -> Msdf.GAUGE;
                case "Coordinates" -> Msdf.GLOBE;
                case "Island" -> Msdf.MUSIC;
                case "Watermark" -> Msdf.STAR;
                case "Speed" -> Msdf.NEXT;
                default -> Msdf.PANEL;
            };
            HudStyle.surface(ctx,x,y,tileWidth,TILE,7f,HudStyle.PANEL,p);
            RenderUtils.rounded(ctx,x,y,tileWidth,TILE,7f,Theme.withAlpha(Theme.accent(),.16f*hover*p));
            RenderUtils.lucide(ctx,icon,x+11,y+10,9f+hover,Theme.mulAlpha(Theme.mix(INK,Theme.accent(),hover),p));
            HudStyle.text(ctx,Msdf.Face.MEDIUM,name,x+21+hover,y+10,Theme.mulAlpha(INK,p),7.5f);
        }
    }

    private void drawMenu(GuiGraphicsExtractor ctx, int sw, int sh, int mx, int my, float dt) {
        float p = menuA.update(menuOpen ? 1f : 0f, dt, 28f);
        if (p < 0.03f || menuTarget == null) return;
        if (adding) {
            drawPicker(ctx,mx,my,dt,p);
            return;
        }
        float h = menuHeight();
        float y = menuY + (1f - p) * 3f;
        RenderUtils.rounded(ctx,menuX-2,y+1,MENU_W+4,h+4,12f,Theme.mulAlpha(0x44000000,p));
        HudStyle.surface(ctx,menuX,y,MENU_W,h,10f,0xf3121319,p);
        RenderUtils.rounded(ctx,menuX+4,y+4,MENU_W-8,SLIDER_H-3,7f,Theme.withAlpha(Theme.accent(),.11f*p));
        RenderUtils.dot(ctx,menuX+12,y+13,2.4f,Theme.mulAlpha(Theme.accent(),p));
        HudStyle.text(ctx,Msdf.Face.MEDIUM,menuTarget.name,menuX+19,y+13,Theme.mulAlpha(INK,p),8.5f);
        float pct = menuTarget.scale;
        HudStyle.text(ctx, Msdf.Face.MEDIUM, "Scale", menuX + 9f, y + 26f, Theme.mulAlpha(MUTED, p), 7.5f);
        String value = Math.round(pct * 100f) + "%";
        float vw = HudStyle.width(Msdf.Face.MEDIUM, value, 7.5f);
        HudStyle.text(ctx, Msdf.Face.MEDIUM, value, menuX + MENU_W - 9f - vw, y + 26f, Theme.mulAlpha(INK, p), 7.5f);
        float tx = menuX + 9f, tw = MENU_W - 18f, ty = y + 35f;
        float t = (pct - MIN_SCALE) / (MAX_SCALE - MIN_SCALE);
        RenderUtils.rounded(ctx, tx, ty, tw, 3f, 1.5f, Theme.mulAlpha(0xFF2C2D32, p));
        RenderUtils.rounded(ctx, tx, ty, Math.max(3f, tw * t), 3f, 1.5f, Theme.mulAlpha(Theme.accent(), p));
        RenderUtils.dot(ctx, tx + tw * t, ty + 1.5f, sliding ? 4.6f : 4f, Theme.mulAlpha(INK, p));

        float iy = y + SLIDER_H + 4f;
        List<Setting> shown = shownOptions();
        // one shared box behind a toggle and the sub-options that belong to it
        for (int i = 0; i < shown.size(); i++) {
            int end = i + 1;
            while (end < shown.size() && shown.get(end).isConditional()) end++;
            if (end > i + 1) {
                RenderUtils.rounded(ctx, menuX + 3f, iy + i * rowHeight, MENU_W - 6f, (end - i) * rowHeight, 5f,
                        Theme.withAlpha(Theme.accent(), .10f * p));
            }
            i = end - 1;
        }
        for (int i = 0; i < shown.size(); i++, iy += rowHeight) {
            Setting s = shown.get(i);
            boolean hv = mx >= menuX + 3f && mx <= menuX + MENU_W - 3f && my >= iy && my <= iy + rowHeight;
            float v = anim("o" + menuTarget.id + i, hv, dt);
            RenderUtils.rounded(ctx, menuX + 3f, iy, MENU_W - 6f, rowHeight, 4f, Theme.withAlpha(0xFFFFFFFF, 0.08f * v * p));
            HudStyle.text(ctx, Msdf.Face.MEDIUM, s.getName(), menuX + 9f, iy + rowHeight / 2f,
                    Theme.mulAlpha(Theme.mix(MUTED, INK, v), p), 7.5f);
            if (s instanceof BooleanSetting flag) {
                float k = anim("switch:"+menuTarget.id+":"+i,flag.get(),dt);
                float sx=menuX+MENU_W-28f, sy=iy+rowHeight*.5f;
                RenderUtils.rounded(ctx,sx,sy-4.5f,19f,9f,4.5f,Theme.mulAlpha(Theme.mix(0xff444650,Theme.accent(),k),p));
                RenderUtils.dot(ctx,sx+4.5f+10f*k,sy,3f,Theme.mulAlpha(Theme.mix(INK,Theme.onAccent(),k),p));
                continue;
            }
            String val = optionValue(s);
            float ow = HudStyle.width(Msdf.Face.MEDIUM, val, 7.5f);
            RenderUtils.rounded(ctx,menuX+MENU_W-13f-ow,iy+rowHeight/2f-5f,ow+8f,10f,4f,Theme.withAlpha(Theme.accent(),.12f*p));
            HudStyle.text(ctx, Msdf.Face.MEDIUM, val, menuX + MENU_W - 9f - ow, iy + rowHeight / 2f,
                    Theme.mulAlpha(Theme.accent(), p), 7.5f);
        }
        if (!menuOptions.isEmpty() && !menuItems.isEmpty()) {
            RenderUtils.hLine(ctx, menuX + 9f, iy + 1.5f, MENU_W - 18f, Theme.mulAlpha(0x1AFFFFFF, p));
            iy += 5f;
        }
        for (int i = 0; i < menuItems.size(); i++, iy += rowHeight) {
            boolean hv = mx >= menuX + 3f && mx <= menuX + MENU_W - 3f && my >= iy && my <= iy + rowHeight;
            float v = anim("m" + i + menuItems.get(i), hv, dt);
            RenderUtils.rounded(ctx, menuX + 3f, iy, MENU_W - 6f, rowHeight, 4f, Theme.withAlpha(0xFFFFFFFF, 0.08f * v * p));
            HudStyle.text(ctx, Msdf.Face.MEDIUM, menuItems.get(i), menuX + 9f, iy + rowHeight / 2f,
                    Theme.mulAlpha(Theme.mix(MUTED, INK, v), p), 7.5f);
        }
    }

    private void sliderTo(double mx) {
        float tx = menuX + 9f, tw = MENU_W - 18f;
        float t = (float) Math.max(0.0, Math.min(1.0, (mx - tx) / tw));
        if (menuTarget != null) setScale(menuTarget, MIN_SCALE + t * (MAX_SCALE - MIN_SCALE), 0, 0);
    }

    private boolean menuClick(double mx, double my, int sw, int sh) {
        if (adding) {
            menuOpen = false;
            for (int i=0; i<menuItems.size(); i++) {
                if (!overTile(i,mx,my)) continue;
                applyMenu(menuItems.get(i),sw,sh);
                break;
            }
            return true;
        }
        float h = menuHeight();
        if (mx >= menuX && mx <= menuX + MENU_W && my >= menuY && my <= menuY + h) {
            if (my < menuY + 19f) return true;
            if (my < menuY + SLIDER_H) {
                sliding = true;
                sliderTo(mx);
                return true;
            }
            float rel = (float) (my - menuY - SLIDER_H - 4f);
            List<Setting> shown = shownOptions();
            int optionRows = shown.size();
            if (rel >= 0f && rel < optionRows * rowHeight) {
                // options stay open so several can be changed in a row
                cycleOption(shown.get((int) (rel / rowHeight)));
                return true;
            }
            float actionRel = rel - optionRows * rowHeight - (optionRows > 0 && !menuItems.isEmpty() ? 5f : 0f);
            int i = (int) Math.floor(actionRel / rowHeight);
            if (actionRel >= 0f && i >= 0 && i < menuItems.size()) applyMenu(menuItems.get(i), sw, sh);
        }
        menuOpen = false;
        return true;
    }

    private void applyMenu(String item, int sw, int sh) {
        HudElement e = menuTarget;
        if (e == null) return;
        if (adding) {
            for (HudElement target : hud().elements()) {
                if (target.visible == null || target.isShown() || !target.name.equals(item)) continue;
                target.visible.set(true);
                if (target instanceof RowElement row) hud().detach(row, addX, addY, sw, sh);
                else target.measure(net.minecraft.client.Minecraft.getInstance(), true);
                target.setFromPosition(Math.max(0, Math.min(addX, sw-target.sw())),
                        Math.max(0, Math.min(addY, sh-target.sh())), sw, sh);
                target.placed = false;
                break;
            }
            return;
        }
        switch (item) {
            case "Detach" -> {
                if (e instanceof RowElement r) {
                    float ry = hud().host().dy;
                    for (InfoHost.RowRect rr : hud().host().rects) {
                        if (rr.row() == r) ry = rr.y() - HudStyle.PAD_Y * hud().host().scale;
                    }
                    hud().detach(r, hud().host().dx, ry, sw, sh);
                    if (hud().host().horizontal()) r.setFromPosition(hud().host().dx, hud().host().dy + hud().host().sh() + 6f, sw, sh);
                    else r.setFromPosition(hud().host().dx + hud().host().sw() + 10f, ry, sw, sh);
                }
            }
            case "Hide" -> {
                if (e.visible != null) e.visible.set(false);
            }
            case "Reset position" -> e.reset();
            default -> {
            }
        }
    }

    private void setScale(HudElement e, float value, int sw, int sh) {
        e.scale = Math.round(Math.max(MIN_SCALE, Math.min(MAX_SCALE, value)) * 100f) / 100f;
    }

    // ═════════════════════════════════════════════════════════════════
    // Input
    // ═════════════════════════════════════════════════════════════════

    /** Returns true when the click was used (so the screen underneath must ignore it). */
    public boolean click(double mx, double my, int button, int sw, int sh) {
        if (menuOpen) return menuClick(mx, my, sw, sh);

        if (button == 0 && hud().island().click((float) mx, (float) my)) return true;

        if (button == 0) {
            InfoHost.RowRect rr = hud().rowAt((float) mx, (float) my);
            if (rr != null) {
                RowElement row = rr.row();
                hud().detach(row, rr.x(), rr.y() - HudStyle.PAD_Y * hud().host().scale, sw, sh);
                beginDrag(row, mx, my);
                return true;
            }
            HudElement e = hud().elementAt((float) mx, (float) my);
            if (e != null) {
                beginDrag(e, mx, my);
                return true;
            }
        } else if (button == 1) {
            InfoHost.RowRect rr = hud().rowAt((float) mx, (float) my);
            if (rr != null) {
                openMenu(rr.row(), (float) mx, (float) my, sw, sh);
                return true;
            }
            HudElement e = hud().elementAt((float) mx, (float) my);
            if (e != null) {
                openMenu(e, (float) mx, (float) my, sw, sh);
                return true;
            } else {
                openMenu(hud().host(), (float) mx, (float) my, sw, sh);
                adding = true;
                addX = (float) mx;
                addY = (float) my;
                menuItems.clear();
                menuOptions.clear();
                for (HudElement target : hud().elements())
                    if (target.visible != null && !target.isShown()) menuItems.add(target.name);
                menuItems.sort(String.CASE_INSENSITIVE_ORDER);
                menuOpen = !menuItems.isEmpty();
                columns = menuItems.size() > 4 ? 2 : 1;
                tileWidth = 68f;
                for (String name : menuItems)
                    tileWidth = Math.max(tileWidth, 31f + HudStyle.width(Msdf.Face.MEDIUM, name, 7.5f));
                int rows = (menuItems.size()+columns-1)/columns;
                menuX = Math.max(4f, Math.min(addX, sw-columns*(tileWidth+GAP)+GAP-4f));
                menuY = Math.max(4f, Math.min(addY, sh-rows*(TILE+GAP)+GAP-4f));
                return true;
            }
        }
        return false;
    }

    private void beginDrag(HudElement e, double mx, double my) {
        drag = new HudManager.Drag();
        drag.element = e;
        drag.grabX = (float) (mx - e.dx);
        drag.grabY = (float) (my - e.dy);
        drag.x = e.dx;
        drag.y = e.dy;
    }

    /** True while an element or the scale slider is being dragged. */
    public boolean active() {
        return drag != null || sliding;
    }

    public boolean dragTo(double mxD, double myD, int sw, int sh) {
        if (sliding) {
            sliderTo(mxD);
            return true;
        }
        if (drag == null) return false;
        HudElement e = drag.element;
        float x = (float) mxD - drag.grabX;
        float y = (float) myD - drag.grabY;
        float ew = e.sw(), eh = e.sh();

        drag.guideX = false;
        drag.guideY = false;

        float cx = (sw - ew) / 2f;
        float cy = (sh - eh) / 2f;
        if (Math.abs(x - 6f) < SNAP) {
            x = 6f;
            drag.guideX = true;
            drag.guideXPos = 6f;
        } else if (Math.abs(x + ew - (sw - 6f)) < SNAP) {
            x = sw - 6f - ew;
            drag.guideX = true;
            drag.guideXPos = sw - 6f;
        } else if (Math.abs(x - cx) < SNAP) {
            x = cx;
            drag.guideX = true;
            drag.guideXPos = sw / 2f;
        }
        if (Math.abs(y - 6f) < SNAP) {
            y = 6f;
            drag.guideY = true;
            drag.guideYPos = 6f;
        } else if (Math.abs(y + eh - (sh - 6f)) < SNAP) {
            y = sh - 6f - eh;
            drag.guideY = true;
            drag.guideYPos = sh - 6f;
        } else if (Math.abs(y - cy) < SNAP) {
            y = cy;
            drag.guideY = true;
            drag.guideYPos = sh / 2f;
        }
        drag.x = Math.max(0f, Math.min(sw - ew, x));
        drag.y = Math.max(0f, Math.min(sh - eh, y));

        drag.dockTarget = null;
        drag.dockHorizontal = null;
        if (e.dockable()) {
            InfoHost host = hud().host();
            if (host.isShown()) {
                float mx = (float) mxD, my = (float) myD;
                float r = host.dx + host.sw(), b = host.dy + host.sh();
                // dropping beside the panel lines the values up left to right, dropping under it stacks them
                boolean beside = mx > r - 6f && mx <= r + 36f && my >= host.dy - 6f && my <= b + 4f;
                boolean under = !beside && my > b && my <= b + 16f && mx >= host.dx - 6f && mx <= r;
                if (beside || under || mx >= host.dx - 6f && mx <= r && my >= host.dy - 6f && my <= b) {
                    drag.dockTarget = host;
                    if (beside) drag.dockHorizontal = true;
                    else if (under) drag.dockHorizontal = false;
                }
            }
        }
        return true;
    }

    public boolean release(int sw, int sh) {
        if (sliding) {
            sliding = false;
            return true;
        }
        if (drag == null) return false;
        HudElement e = drag.element;
        if (drag.dockTarget != null && e instanceof RowElement row) {
            hud().dock(row, drag.dockTarget.id);
            if (drag.dockHorizontal != null) hud().host().setHorizontal(drag.dockHorizontal);
        } else {
            e.setFromPosition(drag.x, drag.y, sw, sh);
        }
        drag = null;
        return true;
    }

    /** Mouse wheel in the options menu: up raises the value under the cursor, down lowers it. */
    private boolean menuScroll(double mx, double my, double amount, int sw, int sh) {
        if (adding || menuTarget == null || amount == 0) return false;
        if (mx < menuX || mx > menuX + MENU_W || my < menuY || my > menuY + menuHeight()) return false;
        float dir = (float) Math.signum(amount);
        if (my < menuY + SLIDER_H) {
            setScale(menuTarget, menuTarget.scale + dir * 0.05f, sw, sh);
            return true;
        }
        List<Setting> shown = shownOptions();
        int i = (int) Math.floor((my - menuY - SLIDER_H - 4f) / rowHeight);
        if (i >= 0 && i < shown.size() && shown.get(i) instanceof NumberSetting n) n.set(n.get() + dir * stepOf(n));
        return true;
    }

    /** Mouse wheel over an element resizes it. Returns true when consumed. */
    public boolean scroll(double mx, double my, double amount, int sw, int sh) {
        if (menuOpen) return menuScroll(mx, my, amount, sw, sh);
        if (drag != null) return false;
        HudElement target = null;
        InfoHost.RowRect rr = hud().rowAt((float) mx, (float) my);
        if (rr != null) target = hud().host();
        else target = hud().elementAt((float) mx, (float) my);
        if (target == null) return false;
        setScale(target, target.scale + (float) Math.signum(amount) * 0.05f, sw, sh);
        return true;
    }
}
