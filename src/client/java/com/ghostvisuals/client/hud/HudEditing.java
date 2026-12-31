package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.Animation;
import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.setting.Setting;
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

    private static final float MENU_W = 212, HEADER = 67, ROW = 23, FOOT = 35;
    private int first, capacity;
    private NumberSetting adjusting;
    private boolean moving;
    private float grabX, grabY;
    private boolean sliding;

    private HudManager hud() {
        return HudManager.get();
    }

    public HudManager.Drag drag;
    private HudElement hovered;
    private final Spring merge = new Spring(0f, 340f, 28f);
    private HudElement mergeTarget;


    private HudElement menuTarget;
    private boolean adding;
    private float addX, addY;
    private float menuX;
    private float menuY;
    private final List<String> menuItems = new ArrayList<>();
    private final List<Setting> menuOptions = new ArrayList<>();
    private final Animation menuA = new Animation(0f);
    private boolean menuOpen;
    /** Seconds since the menu was opened; drives the pop-in animation. */
    private float openTime;
    private float anchorX, anchorY;

    private final Map<String, Animation> anims = new HashMap<>();

    private float anim(String id, boolean on, float dt) {
        return anims.computeIfAbsent(id, k -> new Animation(0f)).update(on ? 1f : 0f, dt, 22f);
    }

    public boolean menuOpen() {
        return menuOpen;
    }

    public void closeMenu() {
        moving = sliding = false;
        adjusting = null;
        menuOpen = false;
    }

    public void cancel() {
        drag = null;
        closeMenu();
        menuOpen = false;
    }

    // ═════════════════════════════════════════════════════════════════
    // Overlay
    // ═════════════════════════════════════════════════════════════════

    public void renderOverlay(GuiGraphicsExtractor ctx, int sw, int sh, int mx, int my, float dt, float open) {
        HudManager h = HudManager.get();
        if (h == null) return;

        HudElement target = drag == null ? null : drag.dockTarget;
        if (mergeTarget != target) {
            merge.set(0f);
            mergeTarget = target;
        }
        if (target != null && Theme.guiAnimations() && HudStyle.glass()) {
            // Morph the drop preview only. Layout and hit boxes stay stable until release.
            HudElement item = drag.element;
            float k = merge.update(1f, dt);
            float left = Math.min(item.dx, target.dx), top = Math.min(item.dy, target.dy);
            float right = Math.max(item.dx + item.sw(), target.dx + target.sw());
            float bottom = Math.max(item.dy + item.sh(), target.dy + target.sh());
            float x = item.dx + (left - item.dx) * k, y = item.dy + (top - item.dy) * k;
            float w = item.sw() + (right - left - item.sw()) * k;
            float hgt = item.sh() + (bottom - top - item.sh()) * k;
            RenderUtils.rounded(ctx, x - 3, y - 3, w + 6, hgt + 6, 8, Theme.accent(.09f * open));
            RenderUtils.border(ctx, x - 3, y - 3, w + 6, hgt + 6, 8, Theme.accent(.68f * open), 1f);
        }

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
                String label = dropTarget && e instanceof Island ? (drag.lyricsMode == Island.LYRICS_TITLE
                        ? Lang.t("Release: in place of song title") : Lang.t("Release: under the island"))
                        : dropTarget ? (drag.dockHorizontal == null ? Lang.t("Release to merge")
                        : drag.dockHorizontal ? Lang.t("Release: left to right") : Lang.t("Release: top to bottom"))
                        : Lang.t(e.name) + (Math.abs(e.scale - 1f) > 0.005f ? "  " + Math.round(e.scale * 100f) + "%" : "");
                float lw = HudStyle.width(Msdf.Face.MEDIUM, label, 7f);
                float ly = e.dy - 14f < 4f ? e.dy + e.sh() + 5f : e.dy - 12f;
                HudStyle.surface(ctx, e.dx - 2f, ly, lw + 10f, 10f, 4f, HudStyle.PANEL, open);
                HudStyle.text(ctx, Msdf.Face.MEDIUM, label, e.dx + 3f, ly + 5f, Theme.mulAlpha(INK, open), 7f);
            }
        }

        if (rowHover != null) {
            RenderUtils.rounded(ctx, rowHover.x() + 2f, rowHover.y(), rowHover.w() - 4f, rowHover.h(), 3f,
                    Theme.withAlpha(0xFFFFFFFF, 0.10f));
            String tip = Lang.t("Click to detach");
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
        listActions();
        first = 0;
        moving = sliding = false;
        adjusting = null;
        resize(sw, sh);
        menuX = Math.clamp(x, 6f, Math.max(6f, sw-MENU_W-6f));
        menuY = Math.clamp(y, 6f, Math.max(6f, sh-menuHeight()-6f));
        menuOpen = true;
        // Replay the pop-in from the cursor every time the menu opens.
        anchorX = x;
        anchorY = y;
        openTime = 0f;
        menuA.set(0f);
    }

    /** The buttons at the bottom of the menu. */
    private void listActions() {
        menuItems.clear();
        if (menuTarget instanceof RowElement r && r.dock != null) menuItems.add("Detach");
        if (menuTarget instanceof Island i && i.lyricsMode() != Island.LYRICS_OFF) menuItems.add("Detach");
        menuItems.add("Hide");
        menuItems.add("Reset");
    }

    /** 0..1 progress of a part of the opening animation. */
    private float stage(float delay, float length) {
        return Theme.guiAnimations() ? Math.clamp((openTime - delay) / length, 0f, 1f) : 1f;
    }

    /** Parts of the menu slide up one after another. */
    private float slideIn(GuiGraphicsExtractor ctx, int index, float alpha) {
        float k = Animation.easeOutCubic(stage(.04f + index * .03f, .2f));
        ctx.pose().pushMatrix();
        ctx.pose().translate(0f, (1f - k) * 7f);
        return alpha * k;
    }

    /** Accent ring that ripples out of the element that was right-clicked. */
    private void drawPulse(GuiGraphicsExtractor ctx) {
        float t = stage(0f, .45f);
        if (!menuOpen || adding || t >= 1f) return;
        HudElement e = scaled();
        float grow = 1f + 7f * Animation.easeOutCubic(t), fade = (1f - t) * (1f - t);
        float x = e.dx - grow, y = e.dy - grow, w = e.sw() + grow * 2f, h = e.sh() + grow * 2f;
        float r = HudStyle.radius(e.sh()) + grow;
        RenderUtils.rounded(ctx, x, y, w, h, r, Theme.withAlpha(Theme.accent(), .16f * fade));
        RenderUtils.border(ctx, x, y, w, h, r, Theme.withAlpha(Theme.accent(), .95f * fade), 1.4f);
    }

    /** Options visible right now; hidden sub-options take no space. */
    private List<Setting> shownOptions() {
        return menuOptions.stream().filter(Setting::isShown).toList();
    }

    private void resize(int sw, int sh) {
        capacity = Math.max(1, (int)((sh - HEADER - FOOT - 12) / ROW));
        first = Math.clamp(first, 0, Math.max(0, shownOptions().size()-capacity));
    }

    private float menuHeight() {
        return HEADER + FOOT + Math.min(capacity, shownOptions().size()) * ROW;
    }

    private HudElement scaled() {
        return menuTarget instanceof RowElement r && r.dock != null ? hud().host() : menuTarget;
    }

    private static int icon(String name) {
        return switch (name) {
            case "FPS", "Speed", "Ping" -> Msdf.GAUGE;
            case "Watermark" -> Msdf.STAR;
            case "Island", "Music", "Lyrics" -> Msdf.MUSIC;
            case "Keystrokes" -> Msdf.KEYBOARD;
            case "Coordinates" -> Msdf.GLOBE;
            case "Armor", "Enemy HUD" -> Msdf.SWORDS;
            case "Potion Effects" -> Msdf.SPARKLES;
            case "Notifications" -> Msdf.INFO;
            case "Inventory" -> Msdf.FOLDER;
            case "Cooldowns", "Time" -> Msdf.CLOCK;
            default -> Msdf.PANEL;
        };
    }

    private static void label(GuiGraphicsExtractor c,String text,float x,float y,float room,float size,int color) {
        text = Lang.t(text);
        float width = HudStyle.width(Msdf.Face.MEDIUM,text,size);
        HudStyle.text(c,Msdf.Face.MEDIUM,text,x,y,color,size*Math.min(1f,room/Math.max(1,width)));
    }

    private static final float TILE = 22f, GAP = 4f;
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
            int icon = icon(name);
            float a = slideIn(ctx, i, p);
            float shared = p;
            p = a;
            HudStyle.surface(ctx,x,y,tileWidth,TILE,7f,HudStyle.PANEL,p);
            RenderUtils.rounded(ctx,x,y,tileWidth,TILE,7f,Theme.withAlpha(Theme.accent(),.16f*hover*p));
            RenderUtils.lucide(ctx,icon,x+11,y+10,9f+hover,Theme.mulAlpha(Theme.mix(INK,Theme.accent(),hover),p));
            label(ctx,name,x+21+hover,y+11,tileWidth-36,7.8f,Theme.mulAlpha(INK,p));
            label(ctx,"+",x+tileWidth-12,y+11,10,10,Theme.mulAlpha(INK,p));
            ctx.pose().popMatrix();
            p = shared;
        }
    }

    private void drawMenu(GuiGraphicsExtractor ctx, int sw, int sh, int mx, int my, float dt) {
        float p = menuA.update(menuOpen ? 1f : 0f, dt, 28f);
        if (!Theme.guiAnimations()) p = menuOpen ? 1f : 0f;
        if (p < 0.03f || menuTarget == null) return;
        if (menuOpen) openTime += dt;
        drawPulse(ctx);
        // Springs out of the cursor when opening, shrinks slightly back into it when closing.
        float pop = !Theme.guiAnimations() ? 1f
                : menuOpen ? .6f + .4f * Animation.easeOutBack(stage(0f, .3f)) : .88f + .12f * p;
        ctx.pose().pushMatrix();
        ctx.pose().translate(anchorX, anchorY);
        ctx.pose().scale(pop, pop);
        ctx.pose().translate(-anchorX, -anchorY);
        if (adding) drawPicker(ctx,mx,my,dt,p);
        else drawOptions(ctx,sw,sh,mx,my,dt,p);
        ctx.pose().popMatrix();
    }

    private void drawOptions(GuiGraphicsExtractor ctx, int sw, int sh, int mx, int my, float dt, float p) {
        resize(sw,sh);
        float h = menuHeight();
        menuX = Math.clamp(menuX, 5f, Math.max(5,sw-MENU_W-5));
        menuY = Math.clamp(menuY, 5f, Math.max(5,sh-h-5));
        float x = menuX, y = menuY, right = x+MENU_W;
        int ink = Theme.mulAlpha(0xfffafaff,p), soft = Theme.mulAlpha(0xffc6cad6,p);
        int accent = Theme.mulAlpha(Theme.accent(),p);
        ctx.nextStratum();
        RenderUtils.rounded(ctx,x-2,y+2,MENU_W+4,h+3,16,Theme.withAlpha(0x040611,.32f*p));
        HudStyle.surface(ctx,x,y,MENU_W,h,14,HudStyle.PANEL,p);
        RenderUtils.rounded(ctx,x,y,MENU_W,h,14,Theme.withAlpha(0x090b16,.61f*p));
        RenderUtils.border(ctx,x,y,MENU_W,h,14,Theme.withAlpha(0xffffff,.21f*p));
        RenderUtils.rounded(ctx,x+9,y+8,20,20,7,Theme.withAlpha(Theme.accent(),.22f*p));
        RenderUtils.lucide(ctx,icon(menuTarget.name),x+19,y+18,12,ink);
        label(ctx,menuTarget.name,x+36,y+13,128,10,ink);
        HudElement owner = scaled();
        String info = owner != menuTarget ? "Watermark group" :
                Math.round(owner.sw())+" x "+Math.round(owner.sh())+" px";
        label(ctx,info,x+36,y+24,130,7,soft);
        RenderUtils.lucide(ctx,Msdf.MOVE,right-41,y+17,10,soft);
        RenderUtils.lucide(ctx,Msdf.CROSS,right-17,y+17,11,ink);
        float shared = p;
        p = slideIn(ctx, 0, shared);
        ink = Theme.mulAlpha(0xfffafaff,p); soft = Theme.mulAlpha(0xffc6cad6,p); accent = Theme.mulAlpha(Theme.accent(),p);
        RenderUtils.rounded(ctx,x+7,y+34,MENU_W-14,29,8,Theme.withAlpha(0xffffff,.075f*p));
        label(ctx,owner==menuTarget?"Scale":"Group scale",x+14,y+43,88,8,ink);
        label(ctx,"-",right-82,y+43,10,10,ink);
        String value = Math.round(owner.scale*100)+"%";
        label(ctx,value,right-65,y+43,30,8,ink);
        label(ctx,"+",right-36,y+43,10,10,ink);
        RenderUtils.lucide(ctx,Msdf.RESET,right-17,y+43,9,soft);
        float t = Math.clamp((owner.scale-MIN_SCALE)/(MAX_SCALE-MIN_SCALE),0f,1f);
        float len = MENU_W-30;
        RenderUtils.rounded(ctx,x+15,y+54,len,3,1.5f,Theme.withAlpha(0xffffff,.18f*p));
        RenderUtils.rounded(ctx,x+15,y+54,Math.max(3,len*t),3,1.5f,accent);
        RenderUtils.dot(ctx,x+15+len*t,y+55.5f,sliding?4.7f:3.8f,ink);
        ctx.pose().popMatrix();
        List<Setting> all = shownOptions();
        int count = Math.min(capacity,all.size());
        for (int i=0;i<count;i++) {
            Setting s = all.get(first+i);
            p = slideIn(ctx, 1 + i, shared);
            ink = Theme.mulAlpha(0xfffafaff,p); soft = Theme.mulAlpha(0xffc6cad6,p); accent = Theme.mulAlpha(Theme.accent(),p);
            float top = y+HEADER+i*ROW, cy = top+ROW/2;
            boolean over = mx>=x+7 && mx<right-7 && my>=top && my<top+ROW;
            float v=anim("opt:"+menuTarget.id+s.getName(),over,dt);
            RenderUtils.rounded(ctx,x+7,top+1,MENU_W-14,ROW-2,6,Theme.withAlpha(0xffffff,(.045f+.08f*v)*p));
            float indent = s.isConditional()?8:0;
            if (indent>0) RenderUtils.dot(ctx,x+15,cy,1.5f,accent);
            label(ctx,s.getName(),x+14+indent,cy,(s instanceof BooleanSetting?145:90)-indent,8,ink);
            if (s instanceof BooleanSetting flag) {
                float k=anim("flag:"+menuTarget.id+s.getName(),flag.get(),dt);
                float left=right-39;
                RenderUtils.rounded(ctx,left,cy-5.5f,25,11,5.5f,Theme.mulAlpha(Theme.mix(0xff595e70,Theme.accent(),k),p));
                RenderUtils.dot(ctx,left+5.5f+14*k,cy,4,Theme.mulAlpha(Theme.mix(INK,Theme.onAccent(),k),p));
            } else {
                String val = s instanceof ModeSetting m ? Lang.t(m.get()) : s instanceof NumberSetting n ? n.display() : "";
                float width = Math.min(62,HudStyle.width(Msdf.Face.MEDIUM,val,7.5f));
                RenderUtils.rounded(ctx,right-104,cy-8,90,16,5,Theme.withAlpha(Theme.accent(),.14f*p));
                label(ctx,val,right-59-width/2,cy,62,7.5f,ink);
                label(ctx,"<",right-100,cy,9,8,soft);
                label(ctx,">",right-24,cy,9,8,soft);
                if (s instanceof NumberSetting n)
                    RenderUtils.rounded(ctx,right-90,cy+6,Math.max(1,62*n.percent()),1,0.5f,accent);
            }
            ctx.pose().popMatrix();
        }
        p = shared;
        accent = Theme.mulAlpha(Theme.accent(),p);
        if (all.size()>count) {
            float unit = ROW*count/all.size();
            RenderUtils.rounded(ctx,right-5,y+HEADER+first*unit,2,unit*count,1,accent);
        }
        float bottom = y+h-FOOT;
        p = slideIn(ctx, 1 + Math.min(count, 6), shared);
        float slot = (MENU_W-14)/menuItems.size();
        for (int i=0;i<menuItems.size();i++) {
            String action = menuItems.get(i);
            float left=x+7+i*slot;
            boolean over = mx>=left && mx<left+slot && my>=bottom+4 && my<bottom+26;
            int color = action.equals("Hide") ? 0xffffa4ab : 0xffeff2ff;
            RenderUtils.rounded(ctx,left+1,bottom+4,slot-2,22,7,Theme.withAlpha(color,(over?.21f:.09f)*p));
            int glyph = action.equals("Hide")?Msdf.EYE:action.equals("Detach")?Msdf.MOVE:Msdf.RESET;
            RenderUtils.lucide(ctx,glyph,left+12,bottom+15,10,Theme.mulAlpha(color,p));
            label(ctx,action,left+22,bottom+15,slot-26,8,Theme.mulAlpha(color,p));
        }
        ctx.pose().popMatrix();
    }

    private void sliderTo(double mx) {
        if (adjusting != null) {
            adjusting.setPercent(Math.clamp((float)(mx-menuX-MENU_W+90)/62f,0f,1f));
            return;
        }
        float t = Math.clamp((float)(mx-menuX-15)/(MENU_W-30),0f,1f);
        setScale(scaled(),MIN_SCALE+t*(MAX_SCALE-MIN_SCALE),0,0);
    }

    private boolean menuClick(double mx,double my,int sw,int sh,int button) {
        if (adding) {
            closeMenu();
            if (button==0) for(int i=0;i<menuItems.size();i++) if(overTile(i,mx,my)) {
                applyMenu(menuItems.get(i),sw,sh);
                break;
            }
            return true;
        }
        resize(sw,sh);
        float x=(float)mx-menuX, y=(float)my-menuY, h=menuHeight();
        if(x<0 || x>=MENU_W || y<0 || y>=h) { closeMenu(); return true; }
        if(y<33 && button==0) {
            if(x>MENU_W-29) closeMenu();
            else { moving=true; grabX=x; grabY=y; }
        } else if(y>=34 && y<50 && button==0) {
            float r=MENU_W-x;
            HudElement e=scaled();
            if(r<25) setScale(e,1,sw,sh);
            else if(r<43 || r>=70 && r<90) setScale(e,e.scale+(r<43?.05f:-.05f),sw,sh);
        } else if(y>=50 && y<63 && button==0) {
            sliding=true;
            sliderTo(mx);
        } else if(y>=HEADER && y<h-FOOT && x>=7 && x<MENU_W-7) {
            Setting s=shownOptions().get(first+(int)((y-HEADER)/ROW));
            int dir=button==1 || x>=MENU_W-104 && x<MENU_W-90 ? -1 : 1;
            if(s instanceof BooleanSetting b && button==0) b.toggle();
            else if(s instanceof ModeSetting m) m.cycle(dir);
            else if(s instanceof NumberSetting n) {
                if(button==0 && x>=MENU_W-90 && x<=MENU_W-28) {
                    adjusting=n;
                    sliding=true;
                    sliderTo(mx);
                } else n.nudge(dir);
            }
            listActions();
            resize(sw,sh);
            menuY=Math.min(menuY,Math.max(5,sh-menuHeight()-5));
        } else if(button==0 && y>=h-FOOT+4 && y<h-FOOT+26 && x>=7 && x<MENU_W-7) {
            int i=(int)((x-7)/((MENU_W-14)/menuItems.size()));
            if(i<menuItems.size()) {
                String action=menuItems.get(i);
                applyMenu(action,sw,sh);
                // stays open after a reset, so the restored values are visible
                if(!action.equals("Reset")) closeMenu();
            }
        }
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
                if (target.replacesGame()) target.goHome();
                else target.setFromPosition(Math.max(0, Math.min(addX, sw-target.sw())),
                        Math.max(0, Math.min(addY, sh-target.sh())), sw, sh);
                target.placed = false;
                break;
            }
            return;
        }
        switch (item) {
            case "Detach" -> {
                if (e instanceof Island i) {
                    i.setLyricsMode(Island.LYRICS_OFF);
                    HudElement lyrics = hud().find("spotifyLyrics");
                    if (lyrics != null) {
                        lyrics.visible.set(true);
                        lyrics.placed = false;
                    }
                }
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
            case "Reset" -> {
                e.reset();
                listActions();
            }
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
        if (menuOpen) return menuClick(mx, my, sw, sh, button);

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
                tileWidth = 92f;
                for (String name : menuItems)
                    tileWidth = Math.max(tileWidth, 38f + HudStyle.width(Msdf.Face.MEDIUM, Lang.t(name), 7.5f));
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
        return drag != null || sliding || moving;
    }

    public boolean dragTo(double mxD, double myD, int sw, int sh) {
        if (moving) {
            menuX=Math.clamp((float)mxD-grabX,5f,Math.max(5,sw-MENU_W-5));
            menuY=Math.clamp((float)myD-grabY,5f,Math.max(5,sh-menuHeight()-5));
            return true;
        }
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
        // an element that replaces a part of the game also snaps to where the game has it
        float[] home = e.replacesGame() ? e.home(sw, sh) : null;
        if (home != null && Math.abs(x - home[0]) < SNAP) {
            x = home[0];
            drag.guideX = true;
            drag.guideXPos = e.defH == HudElement.H.LEFT ? x : e.defH == HudElement.H.RIGHT ? x + ew : x + ew / 2f;
        } else if (Math.abs(x - 6f) < SNAP) {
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
        if (home != null && Math.abs(y - home[1]) < SNAP) {
            y = home[1];
            drag.guideY = true;
            drag.guideYPos = e.defV == HudElement.V.TOP ? y : e.defV == HudElement.V.BOTTOM ? y + eh : y + eh / 2f;
        } else if (Math.abs(y - 6f) < SNAP) {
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
        Island island = hud().island();
        if (e instanceof SpotifyLyrics && island.isShown()) {
            float[] box = island.capsule();
            float mx = (float) mxD, my = (float) myD;
            if (mx >= box[0] - 8f && mx <= box[0] + box[2] + 8f && my >= box[1] - 4f && my <= box[1] + box[3] + 24f) {
                drag.dockTarget = island;
                drag.lyricsMode = my <= box[1] + box[3] ? Island.LYRICS_TITLE : Island.LYRICS_BELOW;
            }
        }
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
        if (moving) { moving=false; return true; }
        if (sliding) {
            adjusting=null;
            sliding = false;
            return true;
        }
        if (drag == null) return false;
        HudElement e = drag.element;
        if (drag.dockTarget != null && e instanceof SpotifyLyrics) {
            hud().island().setLyricsMode(drag.lyricsMode);
        } else if (drag.dockTarget != null && e instanceof RowElement row) {
            hud().dock(row, drag.dockTarget.id);
            if (drag.dockHorizontal != null) hud().host().setHorizontal(drag.dockHorizontal);
        } else {
            e.setFromPosition(drag.x, drag.y, sw, sh);
            if (e.replacesGame()) {
                float[] home = e.home(sw, sh);
                if (Math.abs(drag.x - home[0]) < .01f && Math.abs(drag.y - home[1]) < .01f) e.goHome();
            }
        }
        drag = null;
        return true;
    }

    /** Mouse wheel in the options menu: up raises the value under the cursor, down lowers it. */
    private boolean menuScroll(double mx, double my, double amount, int sw, int sh) {
        if (adding || menuTarget==null || amount==0 || moving || sliding) return true;
        if (mx<menuX || mx>=menuX+MENU_W || my<menuY || my>=menuY+menuHeight()) return true;
        int dir=(int)Math.signum(amount);
        if(my<menuY+HEADER) setScale(scaled(),scaled().scale+dir*.05f,sw,sh);
        else {
            List<Setting> shown=shownOptions();
            int i=first+(int)((my-menuY-HEADER)/ROW);
            if(shown.size()>capacity) first=Math.clamp(first-dir,0,shown.size()-capacity);
            else if(i<shown.size() && shown.get(i) instanceof NumberSetting n) n.nudge(dir);
        }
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
