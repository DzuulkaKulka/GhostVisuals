package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Standalone HUD elements: module list, key binds and key strokes. */
public final class ListElements {

    private ListElements() {}

    // â”€â”€ Enabled modules â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    public static final class ModuleList extends HudElement {
        private final ModeSetting sort = option(new ModeSetting("Sort",
                new String[]{"Longest first", "Shortest first", "A-Z", "By category"}, 0));
        private final ModeSetting align = option(new ModeSetting("Align",
                new String[]{"Right", "Left"}, 0));
        private final BooleanSetting background = option(new BooleanSetting("Background", true));
        private final ModeSetting style = option(HudStyle.tileSetting()).showWhen(background::get);
        private final BooleanSetting accentLine = option(new BooleanSetting("Accent line", true));
        private final BooleanSetting showKeys = option(new BooleanSetting("Show keybind", false));

        private List<Module> active = new ArrayList<>();
        private float rowW;
        private static final float TILE_H = 12f;

        private boolean tiles() {
            return background.get() && style.getIndex() == 1;
        }

        public ModuleList(BooleanSetting vis) {
            super("arraylist", "Module list", vis, H.RIGHT, V.TOP, 6f, 6f, null);
        }

        private String text(Module m) {
            return showKeys.get() && m.getKey() != GLFW.GLFW_KEY_UNKNOWN && m.getKey() != 0
                    ? m.getTitle() + "  " + Lang.t(m.getKeyName()) : m.getTitle();
        }

        private List<Module> compute(boolean editor) {
            List<Module> list = new ArrayList<>(ModuleManager.getInstance().getModules().stream()
                    .filter(Module::isEnabled)
                    .filter(m -> !m.isQuiet())
                    .filter(m -> !m.getName().equalsIgnoreCase("HUD"))
                    .toList());
            if (list.isEmpty() && editor) {
                list = new ArrayList<>(ModuleManager.getInstance().getModules().stream().limit(3).toList());
            }
            Comparator<Module> byWidth = Comparator.comparingDouble(
                    (Module m) -> (double) HudStyle.width(Msdf.Face.MEDIUM, text(m), HudStyle.ROW_EM));
            switch (sort.getIndex()) {
                case 0 -> list.sort(byWidth.reversed());
                case 1 -> list.sort(byWidth);
                case 2 -> list.sort(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
                default -> list.sort(Comparator.comparing((Module m) -> m.getCategory().ordinal())
                        .thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
            }
            return list;
        }

        @Override
        public void measure(Minecraft mc, boolean editor) {
            active = compute(editor);
            rowW = 0f;
            for (Module m : active) {
                rowW = Math.max(rowW, HudStyle.width(Msdf.Face.MEDIUM, text(m), HudStyle.ROW_EM) + (accentLine.get() ? 19f : 12f));
            }
            w = rowW;
            h = active.isEmpty() ? 0f : active.size() * HudStyle.ROW_H + HudStyle.PAD_Y * 2f;
            if (tiles() && h > 0f) h = active.size() * (TILE_H + HudStyle.TILE_GAP) - HudStyle.TILE_GAP;
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
            boolean right = align.getIndex() == 0;
            boolean tiles = tiles();
            if (background.get() && !tiles) HudStyle.panel(ctx, x, y, w, h, alpha);
            float ay = y + (tiles ? (TILE_H - HudStyle.ROW_H) / 2f : HudStyle.PAD_Y);
            for (Module m : active) {
                String t = text(m);
                float tw = HudStyle.width(Msdf.Face.MEDIUM, t, HudStyle.ROW_EM);
                float inset = accentLine.get() ? 13f : 6f;
                float tx = right ? x + w - inset - tw : x + inset;
                if (tiles) {
                    float tileW = tw + inset + 6f;
                    HudStyle.tile(ctx, right ? x + w - tileW : x, ay - (TILE_H - HudStyle.ROW_H) / 2f, tileW, TILE_H, alpha);
                }
                if (accentLine.get()) {
                    float lx = right ? x + w - 8f : x + 6f;
                    RenderUtils.rounded(ctx, lx, ay + HudStyle.ROW_H / 2f - 1f, 2f, 2f, 1f, HudStyle.a(HudStyle.MUTED, alpha));
                }
                HudStyle.text(ctx, Msdf.Face.MEDIUM, t, tx, ay + HudStyle.ROW_H / 2f, HudStyle.a(HudStyle.INK, alpha), HudStyle.ROW_EM);
                ay += tiles ? TILE_H + HudStyle.TILE_GAP : HudStyle.ROW_H;
            }
        }
    }

    // â”€â”€ Key binds â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    public static final class Keybinds extends HudElement {
        private final BooleanSetting title = option(new BooleanSetting("Title", true));
        private final BooleanSetting onlyEnabled = option(new BooleanSetting("Only enabled", false));
        private final ModeSetting sort = option(new ModeSetting("Sort", new String[]{"A-Z", "By key", "By category"}, 0));

        private List<Module> bound = new ArrayList<>();
        private float nameW;
        private float keyW;

        public Keybinds(BooleanSetting vis) {
            super("keybinds", "Keybinds", vis, H.RIGHT, V.CENTER, 6f, 0f, null);
        }

        @Override
        public void measure(Minecraft mc, boolean editor) {
            bound = new ArrayList<>(ModuleManager.getInstance().getModules().stream()
                    .filter(m -> m.getKey() != GLFW.GLFW_KEY_UNKNOWN && m.getKey() != 0)
                    .filter(m -> !onlyEnabled.get() || m.isEnabled())
                    .toList());
            switch (sort.getIndex()) {
                case 0 -> bound.sort(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
                case 1 -> bound.sort(Comparator.comparing(Module::getKeyName, String.CASE_INSENSITIVE_ORDER));
                default -> bound.sort(Comparator.comparing((Module m) -> m.getCategory().ordinal())
                        .thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
            }

            nameW = title.get() ? HudStyle.width(Msdf.Face.MEDIUM, Lang.t("Keybinds"), HudStyle.TITLE_EM) : 0f;
            keyW = 0f;
            for (Module m : bound) {
                nameW = Math.max(nameW, HudStyle.width(Msdf.Face.MEDIUM, m.getTitle(), HudStyle.ROW_EM));
                keyW = Math.max(keyW, HudStyle.width(Msdf.Face.MEDIUM, Lang.t(m.getKeyName()), HudStyle.ROW_EM));
            }
            if (bound.isEmpty() && editor) {
                nameW = Math.max(nameW, HudStyle.width(Msdf.Face.REGULAR, Lang.t("No keybinds set"), HudStyle.ROW_EM));
            }
            w = HudStyle.PAD_X * 2f + nameW + 12f + keyW;
            h = HudStyle.PAD_Y * 2f + (title.get() ? 10f + 3f : 0f) + Math.max(1, bound.size()) * HudStyle.ROW_H;
            if (bound.isEmpty() && !editor) {
                w = 0f;
                h = 0f;
            }
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
            if (w <= 0f) return;
            HudStyle.panel(ctx, x, y, w, h, alpha);
            float cy = y + HudStyle.PAD_Y;
            if (title.get()) {
                HudStyle.text(ctx, Msdf.Face.MEDIUM, Lang.t("Keybinds"), x + HudStyle.PAD_X, cy + 5f,
                        HudStyle.a(HudStyle.INK, alpha), HudStyle.TITLE_EM);
                cy += 10f;
                RenderUtils.hLine(ctx, x + HudStyle.PAD_X, cy + 1.5f, w - HudStyle.PAD_X * 2f, HudStyle.a(HudStyle.LINE, alpha));
                cy += 3f;
            }
            if (bound.isEmpty()) {
                HudStyle.text(ctx, Msdf.Face.REGULAR, Lang.t("No keybinds set"), x + HudStyle.PAD_X,
                        cy + HudStyle.ROW_H / 2f, HudStyle.a(HudStyle.MUTED, alpha), HudStyle.ROW_EM);
                return;
            }
            for (Module m : bound) {
                float mid = cy + HudStyle.ROW_H / 2f;
                // an enabled module lights up both its name and its key in the client accent colour
                int c = m.isEnabled() ? HudStyle.INK : HudStyle.MUTED;
                HudStyle.text(ctx, Msdf.Face.MEDIUM, m.getTitle(), x + HudStyle.PAD_X, mid, HudStyle.a(c, alpha), HudStyle.ROW_EM);
                float kw = HudStyle.width(Msdf.Face.MEDIUM, Lang.t(m.getKeyName()), HudStyle.ROW_EM);
                HudStyle.text(ctx, Msdf.Face.MEDIUM, Lang.t(m.getKeyName()), x + w - HudStyle.PAD_X - kw, mid,
                        HudStyle.a(c, alpha), HudStyle.ROW_EM);
                cy += HudStyle.ROW_H;
            }
        }
    }

    // â”€â”€ Key strokes â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    public static final class Keystrokes extends HudElement {
        private final ModeSetting style = option(HudStyle.tileSetting());
        private final BooleanSetting cps = option(new BooleanSetting("Show CPS", true));
        private final BooleanSetting mouse = option(new BooleanSetting("Mouse buttons", true));
        private final BooleanSetting space = option(new BooleanSetting("Space bar", true));
        private final BooleanSetting rounded = option(new BooleanSetting("Rounded keys", true));
        private final float[] press = new float[7];
        private long lastFrame;

        public Keystrokes(BooleanSetting vis) {
            super("keystrokes", "Keystrokes", vis, H.LEFT, V.BOTTOM, 6f, 6f, null);
        }

        @Override
        public void measure(Minecraft mc, boolean editor) {
            w = 61f;
            if (style.getIndex() == 1) {
                h = 2f * KEY + GAP + (mouse.get() ? GAP + mouseH() : 0f) + (space.get() ? GAP + 9f : 0f);
                return;
            }
            h = 40f + (mouse.get() ? (cps.get() ? 27f : 17f) : 0f) + (space.get() ? 10f : 0f);
        }

        private static final float KEY = 19f, GAP = 2f;

        private float mouseH() {
            return cps.get() ? 25f : 15f;
        }

        /** One key as a tile of its own; it turns white while held. */
        private void cap(GuiGraphicsExtractor ctx, String label, String below, float x, float y, float w, float h, float p, float alpha) {
            float r = rounded.get() ? 5f : 2f;
            HudStyle.surface(ctx, x, y, w, h, r, HudStyle.PANEL, alpha);
            if (p > 0f) RenderUtils.rounded(ctx, x, y, w, h, r, HudStyle.a(0xEAF6F6F6, alpha * p));
            if (label == null) return;
            int ink = Theme.mix(HudStyle.INK, 0xFF101012, p);
            float em = w > KEY ? 6.5f : 8.5f, mid = below == null ? y + h / 2f : y + 8f;
            HudStyle.text(ctx, Msdf.Face.MEDIUM, label, x + (w - HudStyle.width(Msdf.Face.MEDIUM, label, em)) / 2f, mid, HudStyle.a(ink, alpha), em);
            if (below != null) HudStyle.text(ctx, Msdf.Face.MEDIUM, below, x + (w - HudStyle.width(Msdf.Face.MEDIUM, below, em)) / 2f, y + 17.5f,
                    HudStyle.a(ink, alpha), em);
        }

        private void caps(GuiGraphicsExtractor ctx, Minecraft mc, float x, float y, float alpha, boolean live, long now, float dt) {
            var keys = mc.options;
            float step = KEY + GAP, row = y + step;
            cap(ctx, "W", null, x + step, y, KEY, KEY, response(0, live && keys.keyUp.isDown(), dt), alpha);
            cap(ctx, "A", null, x, row, KEY, KEY, response(1, live && keys.keyLeft.isDown(), dt), alpha);
            cap(ctx, "S", null, x + step, row, KEY, KEY, response(2, live && keys.keyDown.isDown(), dt), alpha);
            cap(ctx, "D", null, x + step * 2f, row, KEY, KEY, response(3, live && keys.keyRight.isDown(), dt), alpha);
            row += step;
            if (mouse.get()) {
                float half = (w - GAP) / 2f;
                cap(ctx, Lang.t("LMB"), cps.get() ? (live ? ClickRate.LEFT.count(now) : 0) + " CPS" : null, x, row, half, mouseH(),
                        response(4, live && mc.mouseHandler.isLeftPressed(), dt), alpha);
                cap(ctx, Lang.t("RMB"), cps.get() ? (live ? ClickRate.RIGHT.count(now) : 0) + " CPS" : null, x + half + GAP, row, half, mouseH(),
                        response(5, live && mc.mouseHandler.isRightPressed(), dt), alpha);
                row += mouseH() + GAP;
            }
            if (space.get()) {
                float p = response(6, live && keys.keyJump.isDown(), dt);
                cap(ctx, null, null, x, row, w, 9f, p, alpha);
                RenderUtils.rounded(ctx, x + w / 2f - 12f, row + 3.5f, 24f, 2f, 1f, HudStyle.a(Theme.mix(HudStyle.INK, 0xFF101012, p), alpha * .7f));
            }
        }

        private float response(int slot, boolean held, float dt) {
            // Respond on the first frame even for a short click, then fade on release.
            float p = held ? 1f : press[slot] * (float) Math.exp(-19f * dt);
            return press[slot] = p < 0.01f ? 0f : p;
        }

        private void key(GuiGraphicsExtractor ctx, String label, float cx, float cy, float p, float alpha, boolean small) {
            float em = small ? 6.5f : 8.5f;
            if (p > 0f) {
                float width = small ? 24f : 16f;
                RenderUtils.rounded(ctx, cx - width / 2f, cy - 7f, width, 14f, rounded.get() ? 6f : 2f,
                        HudStyle.a(0xEAF6F6F6, alpha * p));
            }
            int ink = Theme.mix(small ? 0xFFDDDDDF : HudStyle.INK, 0xFF101012, p);
            float tw = HudStyle.width(Msdf.Face.MEDIUM, label, em);
            HudStyle.text(ctx, Msdf.Face.MEDIUM, label, cx - tw * 0.5f, cy, HudStyle.a(ink, alpha), em);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
            Minecraft mc = Minecraft.getInstance();
            long now = System.nanoTime();
            float elapsed = Math.min(1f, (now - lastFrame) * 1e-9f);
            lastFrame = now;
            boolean live = mc.gui.screen() == null && mc.isWindowActive();
            if (style.getIndex() == 1) {
                caps(ctx, mc, x, y, alpha, live, now, elapsed);
                return;
            }
            var keys = mc.options;
            float mid = x + w * 0.5f;
            HudStyle.surface(ctx, x, y, w, h, rounded.get() ? 12f : 3f, HudStyle.PANEL, alpha);
            key(ctx, "W", mid, y + 12f, response(0, live && keys.keyUp.isDown(), elapsed), alpha, false);
            key(ctx, "A", mid - 18f, y + 28f, response(1, live && keys.keyLeft.isDown(), elapsed), alpha, false);
            key(ctx, "S", mid, y + 28f, response(2, live && keys.keyDown.isDown(), elapsed), alpha, false);
            key(ctx, "D", mid + 18f, y + 28f, response(3, live && keys.keyRight.isDown(), elapsed), alpha, false);
            if (mouse.get()) {
                RenderUtils.hLine(ctx, x + 9f, y + 37f, w - 18f, HudStyle.a(HudStyle.LINE, alpha));
                key(ctx, Lang.t("LMB"), mid - 13f, y + 46f, response(4, live && mc.mouseHandler.isLeftPressed(), elapsed), alpha, true);
                key(ctx, Lang.t("RMB"), mid + 13f, y + 46f, response(5, live && mc.mouseHandler.isRightPressed(), elapsed), alpha, true);
                if (cps.get()) {
                    key(ctx, (live ? ClickRate.LEFT.count(now) : 0) + " CPS", mid - 13f, y + 57f, 0f, alpha, true);
                    key(ctx, (live ? ClickRate.RIGHT.count(now) : 0) + " CPS", mid + 13f, y + 57f, 0f, alpha, true);
                }
            }
            if (space.get()) {
                float p = response(6, live && keys.keyJump.isDown(), elapsed);
                float width = 24f + 14f * p;
                RenderUtils.rounded(ctx, mid - width / 2f, y + h - 9.5f, width, 2f, 1f,
                        HudStyle.a(HudStyle.INK, alpha * (0.46f + 0.54f * p)));
            }
        }
    }
}
