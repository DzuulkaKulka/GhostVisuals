package com.ghostvisuals.client.hud;

import com.google.gson.JsonObject;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Owns every HUD element: layout, merging rows into the info panel, rendering and persistence. */
public final class HudManager {

    /** State of an in-progress drag in the editor. */
    public static final class Drag {
        public HudElement element;
        public float x;
        public float y;
        public float grabX;
        public float grabY;
        public HudElement dockTarget;
        /** Island lyrics mode applied on release when the lyrics are dropped onto the island. */
        public int lyricsMode;
        /** Layout the panel switches to on release; null keeps the current one. */
        public Boolean dockHorizontal;
        public boolean guideX;
        public boolean guideY;
        public float guideXPos;
        public float guideYPos;
    }

    private static HudManager instance;

    public static HudManager get() {
        return instance;
    }

    private final List<HudElement> elements = new ArrayList<>();
    private final InfoHost host;
    private final Island island;

    private final HudElement scoreboard;
    private final HudElement hotbar;
    private final HudElement title;
    private final NotificationsHud notifications;
    private final ArmorWatch armorWatch = new ArmorWatch();

    public HudManager(BooleanSetting watermark, BooleanSetting fps, BooleanSetting coords,
                      BooleanSetting speed, BooleanSetting keystrokes, BooleanSetting effects, BooleanSetting cooldowns,
                      BooleanSetting moduleList, BooleanSetting islandVis, BooleanSetting lyrics,
                      BooleanSetting enemy, BooleanSetting armor, BooleanSetting music,
                      BooleanSetting scoreboard, BooleanSetting hotbar, BooleanSetting inventory,
                      BooleanSetting ping, BooleanSetting notifications, BooleanSetting title) {
        instance = this;
        host = new InfoHost(watermark);
        island = new Island(islandVis);
        elements.add(host);
        elements.add(new Rows.Fps(fps));
        elements.add(new Rows.Xyz(coords));
        elements.add(new Rows.Bps(speed));
        elements.add(new Rows.Ping(ping));
        elements.add(new Timers(effects, true));
        elements.add(new Timers(cooldowns, false));
        elements.add(new ListElements.Keystrokes(keystrokes));
        elements.add(new ListElements.ModuleList(moduleList));

        elements.add(new SpotifyLyrics(lyrics));
        elements.add(new EnemyHud(enemy));
        elements.add(new ArmorHud(armor));
        elements.add(new MusicHud(music));
        this.scoreboard = new ScoreboardHud(scoreboard);
        elements.add(this.scoreboard);
        this.hotbar = new HotbarHud(hotbar);
        elements.add(this.hotbar);
        elements.add(new InventoryHud(inventory));
        this.notifications = new NotificationsHud(notifications, island);
        elements.add(this.notifications);
        this.title = new TitleHud(title);
        elements.add(this.title);
        elements.add(island);
    }

    public List<HudElement> elements() {
        return elements;
    }

    public HudElement targetHud() {
        return find("targethud");
    }

    /** True while the Scoreboard element draws the sidebar instead of the game. */
    public static boolean replacesScoreboard() {
        return instance != null && com.ghostvisuals.client.module.modules.visuals.Hud.isActive() && instance.scoreboard.isShown();
    }

    /** True while the Title element draws the server's titles instead of the game. */
    public static boolean replacesTitle() {
        return instance != null && com.ghostvisuals.client.module.modules.visuals.Hud.isActive() && instance.title.isShown();
    }

    /** True while the Hotbar element draws the item slots instead of the game. */
    public static boolean replacesHotbar() {
        return instance != null && com.ghostvisuals.client.module.modules.visuals.Hud.isActive() && instance.hotbar.isShown();
    }

    /**
     * Where the game's hearts and experience bar belong while the Hotbar element is in use: the middle of the
     * glass panel, just above it, and its scale. Null leaves them at the bottom of the screen (element off, or
     * pushed so high that they would not fit above it).
     */
    public static float[] hotbarAnchor() {
        if (!replacesHotbar()) return null;
        HudElement bar = instance.hotbar;
        if (!bar.placed || bar.w <= 0f) return null;
        float scale = bar.drawScale(), top = bar.dy - 3f * scale;
        if (top < 32f * scale) return null;
        return new float[] {bar.dx + bar.sw() / 2f, top, scale};
    }

    public Island island() {
        return island;
    }

    /** A left click on the play/skip buttons of the island or the Music element. */
    public boolean mediaClick(float mx, float my) {
        if (island.isShown() && !island.hiddenByBoss() && island.click(mx, my)) return true;
        for (HudElement e : elements)
            if (e instanceof MusicHud music && music.isShown() && music.click(mx, my)) return true;
        return false;
    }

    public InfoHost host() {
        return host;
    }

    public HudElement find(String id) {
        for (HudElement e : elements) if (e.id.equals(id)) return e;
        return null;
    }

    public List<RowElement> dockedRows(String hostId) {
        List<RowElement> rows = new ArrayList<>();
        for (HudElement e : elements) {
            if (e instanceof RowElement r && hostId.equals(r.dock) && r.isShown()) rows.add(r);
        }
        return rows;
    }

    // ── Merge / detach ────────────────────────────────────────────────

    /** Pulls a row out of its panel; it keeps its current on-screen position and fades in as its own panel. */
    public void detach(RowElement row, float screenX, float screenY, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        row.dock = null;
        row.measure(mc, true);
        row.dx = screenX;
        row.dy = screenY;
        row.placed = true;
        row.scale = host.scale;
        row.appear = 0f;
        row.dockAlpha = 1f;
        row.setFromPosition(row.dx, row.dy, sw, sh);
    }

    public void dock(RowElement row, String hostId) {
        row.dock = hostId;
        row.dockAlpha = 0f;
    }

    public void resetAll() {
        for (HudElement e : elements) e.reset();
    }

    // ── Rendering ─────────────────────────────────────────────────────

    public void render(GuiGraphicsExtractor ctx, int sw, int sh, float dt, boolean editor, Drag drag) {
        render(ctx, sw, sh, dt, editor, drag, null);
    }

    /** @param only when not null, only this element is drawn (used while the HUD module itself is off) */
    public void render(GuiGraphicsExtractor ctx, int sw, int sh, float dt, boolean editor, Drag drag, HudElement only) {
        renderLayer(ctx, sw, sh, dt, editor, drag, only, false);
    }

    public void renderBody(GuiGraphicsExtractor ctx, int sw, int sh, float dt) {
        for (HudElement e : elements) {
            if (e instanceof EnemyHud enemy && e.followsWorld() && e.isShown()) {
                enemy.forEachBody(sw, sh, () -> renderLayer(ctx, sw, sh, dt, false, null, enemy, true));
                return;
            }
        }
    }

    private void renderLayer(GuiGraphicsExtractor ctx, int sw, int sh, float dt, boolean editor,
                             Drag drag, HudElement only, boolean bodyPass) {
        Minecraft mc = Minecraft.getInstance();
        if (com.ghostvisuals.client.gui.Theme.background() != 0) com.ghostvisuals.client.gui.GlassBackdrop.request();
        float k = 1f - (float) Math.exp(-14f * dt);
        float follow = 1f - (float) Math.exp(-20f * dt);

        if (!bodyPass) for (HudElement e : elements) {
            if (e instanceof RowElement r) {
                r.dockAlpha += ((r.dock != null ? 1f : 0f) - r.dockAlpha) * k;
                r.appear += (1f - r.appear) * k;
            }
        }

        // Measure the animated island once, before placing free-standing counters.
        if (!island.isShown()) BossBars.mode = BossBars.IGNORE;
        Combat.enabled = island.isShown() && island.combatAlerts();
        // Layout editor: every enabled element shows, with sample content if idle. An open chat looks like the game.
        boolean editing = editor;
        boolean reserveIsland = only == null && island.isShown() && (editing || !island.hiddenByBoss());
        if (!editor && !bodyPass && only == null)
            armorWatch.check(mc, island.watchesArmor() ? island.durabilityLimit() : notifications.durabilityLimit());
        if (reserveIsland) island.measure(mc, editor);
        for (HudElement e : elements) {
            if (only != null && e != only) continue;
            // The layout editor uses the saved screen anchor, even after a world-space frame.
            boolean preview = e instanceof EnemyHud && editor;
            if (!preview && only == null && e instanceof EnemyHud && e.followsWorld()) continue;
            if (!e.isShown()) continue;
            if (e == island && !editing && island.hiddenByBoss()) continue;
            if (e instanceof RowElement r && r.dock != null) continue;

            if (e != island) e.measure(mc, editing);
            if (e.w <= 0f || e.h <= 0f) continue;

            float tx = e.anchorX(sw);
            float ty = e.anchorY(sh);
            // The centre anchor must never follow changes to FPS, speed or coordinates.
            if (reserveIsland && e instanceof RowElement && drag == null && !editor) {
                float ix = Math.clamp(island.anchorX(sw), 0f, Math.max(0f, sw - island.sw()));
                float iy = Math.clamp(island.anchorY(sh), 0f, Math.max(0f, sh - island.sh()));
                if (ty < iy + island.sh() + 3f && ty + e.sh() + 3f > iy
                        && tx < ix + island.sw() + 4f && tx + e.sw() + 4f > ix) {
                    float beside = tx + e.sw() * 0.5f < ix + island.sw() * 0.5f
                            ? ix - e.sw() - 4f : ix + island.sw() + 4f;
                    boolean nearHost = host.isShown() && ty < host.dy + host.sh() + 4f
                            && ty + e.sh() + 4f > host.dy;
                    if (nearHost && beside < host.dx + host.sw() + 4f && beside + e.sw() + 4f > host.dx) {
                        tx = host.dx;
                        ty = host.dy + host.sh() + 4f;
                    } else if (beside >= 0f && beside + e.sw() <= sw) {
                        tx = beside;
                    } else {
                        ty = iy + island.sh() + 4f;
                    }
                }
            }
            boolean glued = false;
            if (!editor && !preview && e.followsWorld()) {
                float[] wp = e.worldPosition(sw, sh);
                if (wp == null) continue;
                e.dx = wp[0];
                e.dy = wp[1];
                e.placed = true;
                glued = true;
            }
            if (glued) {
                // position comes straight from the world projection
            } else if (drag != null && drag.element == e) {
                e.dx = drag.x;
                e.dy = drag.y;
            } else if (preview || !e.placed || e == island) {
                e.dx = tx;
                e.dy = ty;
                e.placed = true;
            } else {
                e.dx += (tx - e.dx) * follow;
                e.dy += (ty - e.dy) * follow;
                if (Math.abs(tx - e.dx) < 0.05f) e.dx = tx;
                if (Math.abs(ty - e.dy) < 0.05f) e.dy = ty;
            }
            e.dx = Math.max(0f, Math.min(Math.max(0f, sw - e.sw()), e.dx));
            e.dy = Math.max(0f, Math.min(Math.max(0f, sh - e.sh()), e.dy));

            var pose = ctx.pose();
            pose.pushMatrix();
            // user scale around the top-left corner
            if (Math.abs(e.drawScale() - 1f) > 0.001f) {
                pose.translate(e.dx, e.dy);
                pose.scale(e.drawScale(), e.drawScale());
                pose.translate(-e.dx, -e.dy);
            }
            float pop = e instanceof RowElement r2 ? 0.94f + 0.06f * r2.appear : 1f;
            if (pop < 0.999f) {
                float cx = e.dx + e.w / 2f, cy = e.dy + e.h / 2f;
                pose.translate(cx, cy);
                pose.scale(pop, pop);
                pose.translate(-cx, -cy);
            }
            e.draw(ctx, e.dx, e.dy, 1f, dt, e == island ? editor : editing);
            pose.popMatrix();
        }
    }

    /** Top-most element under the cursor (standalone elements and the info panel). */
    public HudElement elementAt(float mx, float my) {
        for (int i = elements.size() - 1; i >= 0; i--) {
            HudElement e = elements.get(i);
            if (!e.isShown()) continue;
            if (e instanceof RowElement r && r.dock != null) continue;
            if (e.w <= 0f) continue;
            if (mx >= e.dx && mx <= e.dx + e.sw() && my >= e.dy && my <= e.dy + e.sh()) return e;
        }
        return null;
    }

    /** The merged row under the cursor, or null. */
    public InfoHost.RowRect rowAt(float mx, float my) {
        for (InfoHost.RowRect rr : host.rects) {
            if (mx >= rr.x() && mx <= rr.x() + rr.w() && my >= rr.y() && my <= rr.y() + rr.h()) return rr;
        }
        return null;
    }

    // ── Persistence ───────────────────────────────────────────────────

    public JsonObject saveLayout() {
        JsonObject root = new JsonObject();
        for (HudElement e : elements) {
            JsonObject o = new JsonObject();
            o.addProperty("h", e.ha.name());
            o.addProperty("v", e.va.name());
            o.addProperty("ox", Math.round(e.ox * 10f) / 10f);
            o.addProperty("oy", Math.round(e.oy * 10f) / 10f);
            o.addProperty("scale", e.scale);
            if (e.dock != null) o.addProperty("dock", e.dock);
            JsonObject opts = new JsonObject();
            for (Setting s : e.options) {
                if (s instanceof BooleanSetting b) opts.addProperty(s.getName(), b.get());
                else if (s instanceof NumberSetting n) opts.addProperty(s.getName(), n.get());
                else if (s instanceof ModeSetting m) opts.addProperty(s.getName(), m.getIndex());
            }
            if (!opts.isEmpty()) o.add("options", opts);
            root.add(e.id, o);
        }
        return root;
    }

    /** Elements and options the config does not mention go back to {@code defaults}. */
    public void loadLayout(JsonObject root, JsonObject defaults) {
        for (HudElement e : elements) {
            if (!place(e, root)) place(e, defaults);
            for (Setting s : e.options) if (!option(e, s, root)) option(e, s, defaults);
        }
    }

    private static JsonObject entry(HudElement e, JsonObject root) {
        return root != null && root.has(e.id) && root.get(e.id).isJsonObject() ? root.getAsJsonObject(e.id) : null;
    }

    private boolean place(HudElement e, JsonObject root) {
        JsonObject o = entry(e, root);
        if (o == null) return false;
        try {
            HudElement.H ha = HudElement.H.valueOf(o.get("h").getAsString());
            HudElement.V va = HudElement.V.valueOf(o.get("v").getAsString());
            float ox = o.get("ox").getAsFloat(), oy = o.get("oy").getAsFloat();
            float scale = o.has("scale") ? o.get("scale").getAsFloat() : 1f;
            if (!Float.isFinite(ox + oy + scale)) return false;
            String dock = o.has("dock") ? o.get("dock").getAsString() : null;
            e.ha = ha;
            e.va = va;
            e.ox = ox;
            e.oy = oy;
            e.scale = Math.max(0.1f, Math.min(2.0f, scale));
            // a dock that does not exist would hide the element
            e.dock = e instanceof RowElement && host.id.equals(dock) ? dock : null;
            if (e instanceof RowElement r) r.dockAlpha = r.dock != null ? 1f : 0f;
            return true;
        } catch (RuntimeException broken) {
            return false;
        }
    }

    private static boolean option(HudElement e, Setting s, JsonObject root) {
        JsonObject o = entry(e, root);
        if (o == null || !o.has("options") || !o.get("options").isJsonObject()) return false;
        var v = o.getAsJsonObject("options").get(s.getName());
        if (v == null) return false;
        try {
            if (s instanceof BooleanSetting b) b.set(v.getAsBoolean());
            else if (s instanceof NumberSetting n) n.set(v.getAsFloat());
            else if (s instanceof ModeSetting m) m.setIndex(v.getAsInt());
            return true;
        } catch (RuntimeException broken) {
            return false;
        }
    }
}
