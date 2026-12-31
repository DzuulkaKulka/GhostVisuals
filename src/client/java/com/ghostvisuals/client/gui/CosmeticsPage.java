package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.cosmetics.Back;
import com.ghostvisuals.client.cosmetics.Cosmetics;
import com.ghostvisuals.client.emote.EmotePreview;
import com.ghostvisuals.client.hud.ToggleSound;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.modules.visuals.Hats;
import com.ghostvisuals.client.module.modules.visuals.KnifeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static com.ghostvisuals.client.gui.ClickGuiScreen.*;

/** The Cosmetics page of the menu: tabs on top, then a picture for everything you can wear. */
final class CosmeticsPage {
    static final int MELEE = 0, HATS = 1, BACK = 2, SKINS = 3, CAPES = 4;
    static final String[] TABS = {"Melee", "Hats", "On your back", "Skins", "Capes"};
    private static final float TAB_Y = 95f, TAB_H = 36f;
    private static final float BAR_H = 58f, HEAD = 40f, CARD_GAP = 12f, CARD_H = 136f;
    private static final int KNIFE_COLUMNS = 6;

    /** The tab that was open last. */
    private static int tab;

    private final ClickGuiScreen ui;
    private final Animation tabAnim = new Animation(tab), turn = new Animation(tab == CAPES || tab == BACK ? 205f : -22f);

    CosmeticsPage(ClickGuiScreen ui) {
        this.ui = ui;
    }

    static KnifeModule knives() {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module instanceof KnifeModule knife) return knife;
        }
        throw new IllegalStateException("no knives");
    }

    static Hats hats() {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module instanceof Hats hats) return hats;
        }
        throw new IllegalStateException("no hats");
    }

    /** The tab where the things of a module without a tile of its own are. */
    static int tabOf(Module module) {
        return module instanceof Hats ? HATS : MELEE;
    }

    void open(int tab) {
        CosmeticsPage.tab = tab;
        ui.scrollTarget = 0f;
        ui.configInputFocused = false;
        Cosmetics.quiet();
        ui.resetContent();
    }

    // ── Tabs ──────────────────────────────────────────────────────────

    private static float tabW() {
        return Lang.polish() ? 90f : 96f;
    }

    private static float tabsX() {
        return WIN_W - PAD - TABS.length * tabW() - 8f;
    }

    void drawTabs(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float x = tabsX(), w = tabW(), pos = Theme.guiAnimations() ? tabAnim.update(tab, dt, 20f) : tab;
        RenderUtils.rounded(ctx, x - 4f, TAB_Y - 4f, w * TABS.length + 8f, TAB_H + 8f, 14f, ui.m(ui.solidMode() ? 0xFF1C1C1F : 0x33000000));
        RenderUtils.rounded(ctx, x + pos * w, TAB_Y, w, TAB_H, 10f, ui.m(Theme.mulAlpha(Theme.highlight(), .92f)));
        for (int i = 0; i < TABS.length; i++) {
            float on = clamp01(1f - Math.abs(pos - i));
            boolean over = hit(mx, my, x + i * w, TAB_Y, w, TAB_H);
            int ink = Theme.mix(over ? INK : TEXT_2, Theme.isMono() ? 0xFF171717 : Theme.onAccent(), on);
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t(TABS[i]), x + (i + .5f) * w, TAB_Y + TAB_H / 2f, ui.m(ink), s(13f));
        }
    }

    boolean tabClick(float mx, float my) {
        float x = tabsX();
        if (!hit(mx, my, x, TAB_Y, TABS.length * tabW(), TAB_H)) return false;
        int i = Math.min(TABS.length - 1, (int) ((mx - x) / tabW()));
        if (i != tab) open(i);
        return true;
    }

    // ── Content ───────────────────────────────────────────────────────

    private static int rows(int count, int columns) {
        return (count + columns - 1) / columns;
    }

    float height() {
        float row = CARD_H + CARD_GAP;
        return switch (tab) {
            case MELEE -> BAR_H + KnifeModule.knives().length * (HEAD + rows(KnifeModule.styles().length, KNIFE_COLUMNS) * row);
            case HATS -> BAR_H + CARD_GAP + rows(Hats.NAMES.length, HAT_COLUMNS) * row;
            case CAPES, SKINS -> studioHeight(tab == CAPES);
            default -> BAR_H + rows(Back.NAMES.length, BACK_COLUMNS) * row;
        };
    }

    void draw(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        ui.cfgHits.clear();
        if (my < LIST_TOP - 4f || my > LIST_BOTTOM) my = -10000f;
        switch (tab) {
            case MELEE -> melee(ctx, mx, my, dt);
            case HATS -> hats(ctx, mx, my, dt);
            case CAPES, SKINS -> studio(ctx, tab == CAPES, mx, my, dt);
            default -> back(ctx, mx, my, dt);
        }
    }

    /** What is worn now, with the buttons that belong to the tab. */
    private void bar(GuiGraphicsExtractor ctx, String worn, String nothing, String about, float mx, float my, float dt,
                     Runnable takeOff, String more, float moreW, Runnable openMore) {
        float x = gridX, y = LIST_TOP - ui.scrollAnim.get(), mid = y + BAR_H / 2f, by = mid - 14f;
        ui.moduleShadow(ctx, x, y, gridW, BAR_H);
        float bx = x + gridW - 16f - moreW;
        ui.cfgButton(ctx, "cosMore", more, bx, by, moreW, false, false, null, mx, my, dt, openMore);
        if (worn != null) ui.cfgButton(ctx, "cosOff", Lang.t("Take off"), bx - 8f - 86f, by, 86f, false, false, null, mx, my, dt, takeOff);
        float tx = x + 18f;
        if (worn == null) {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, nothing, tx, mid - 10f, ui.m(INK), s(15f));
        } else {
            String lead = Lang.t("Wearing");
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, lead, tx, mid - 10f, ui.m(TEXT_2), s(14f));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, worn, tx + RenderUtils.stringWidth(Msdf.Face.REGULAR, lead) * s(14f) + 6f,
                    mid - 10f, ui.m(INK), s(16f));
        }
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, about, tx, mid + 11f, ui.m(MUTED), s(12f));
    }

    private void melee(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        KnifeModule knives = knives();
        String[] names = KnifeModule.knives(), styles = KnifeModule.styles();
        bar(ctx, knives.isEnabled() ? knives.worn() : null, Lang.t("You are holding a normal sword"),
                Lang.t("Pick one and every sword in your hand looks like it"), mx, my, dt,
                () -> wear(knives, -1, 0), Lang.t("Keys and sound"), Lang.polish() ? 128f : 118f, () -> ui.inspect(knives));
        float y = LIST_TOP - ui.scrollAnim.get() + BAR_H;
        float w = (gridW - CARD_GAP * (KNIFE_COLUMNS - 1)) / KNIFE_COLUMNS, row = CARD_H + CARD_GAP;
        for (int k = 0; k < names.length; k++) {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, names[k], gridX + 6f, y + HEAD / 2f + 2f, ui.m(INK), s(16f));
            y += HEAD;
            for (int i = 0; i < styles.length; i++) {
                float cx = gridX + i % KNIFE_COLUMNS * (w + CARD_GAP), cy = y + i / KNIFE_COLUMNS * row;
                if (cy + CARD_H < LIST_TOP - 8f || cy > LIST_BOTTOM + 8f) continue;
                boolean worn = knives.isWearing(k, i);
                int knife = k, style = i;
                Identifier picture = Photos.get("melee/" + picture(names[k], styles[i]));
                card(ctx, "melee" + k + "_" + i, KnifeModule.styleName(i), worn, cx, cy, w, mx, my, dt,
                        () -> wear(knives, worn ? -1 : knife, style), (px, py, tint) -> {
                            if (picture != null) ImgSdf.draw(ctx, picture, px - 68f, py - 47.6f, 136f, 95.2f, 0f, tint);
                        });
            }
            y += rows(styles.length, KNIFE_COLUMNS) * row;
        }
    }

    /** The file of a knife: "M9 Bayonet", "Black Pearl" is m9_black_pearl. */
    private static String picture(String knife, String style) {
        return (knife.split(" ")[0] + "_" + style.replace(' ', '_')).toLowerCase(Locale.ROOT);
    }

    private static void wear(KnifeModule knives, int knife, int style) {
        if (knife < 0) knives.setEnabled(false);
        else knives.equip(knife, style);
        ToggleSound.play(knife >= 0);
    }

    // ── Hats ──────────────────────────────────────────────────────────

    private static final int HAT_COLUMNS = 6;

    private void hats(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        Hats hats = hats();
        int item = hats.worn();
        bar(ctx, item < 0 ? null : Lang.t(Hats.NAMES[item]), Lang.t("Nothing on your head"),
                Lang.t("You see it with F5, colors and size are in the settings"), mx, my, dt,
                () -> cover(-1), Lang.t("Hat settings"), Lang.polish() ? 146f : 108f, () -> ui.inspect(hats));
        float y = LIST_TOP - ui.scrollAnim.get() + BAR_H + CARD_GAP;
        float w = (gridW - CARD_GAP * (HAT_COLUMNS - 1)) / HAT_COLUMNS;
        for (int i = 0; i < Hats.NAMES.length; i++) {
            int one = i;
            Identifier picture = Photos.get(Hats.picture(i));
            card(ctx, "hat" + i, Lang.t(Hats.NAMES[i]), item == i, gridX + i % HAT_COLUMNS * (w + CARD_GAP), y + i / HAT_COLUMNS * (CARD_H + CARD_GAP), w, mx, my, dt,
                    () -> cover(item == one ? -1 : one), (px, py, tint) -> {
                        if (picture != null) ImgSdf.draw(ctx, picture, px - 71f, py - 49.7f, 142f, 99.4f, 0f, tint);
                    });
        }
    }

    private static void cover(int item) {
        hats().wear(item);
        ToggleSound.play(item >= 0);
    }

    // ── The back ──────────────────────────────────────────────────────

    private static final float BACK_SIDE = 380f, BACK_X = gridX + BACK_SIDE + 16f, BACK_W = gridW - BACK_SIDE - 16f;
    private static final String[] BACK_ABOUT = {"They beat when you jump and fold when you sneak", "They beat when you jump and fold when you sneak",
            "Hops a little with every step", "Flies behind you on a string, run and it follows", "Five of them float above you and bump into each other"};
    private static final int BACK_COLUMNS = 3;

    /** You from behind, next to everything that can hang there. */
    private void back(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        int item = Back.worn();
        side(ctx, BACK_SIDE, mx, my, dt);
        float y = LIST_TOP - ui.scrollAnim.get(), mid = y + BAR_H / 2f;
        ui.moduleShadow(ctx, BACK_X, y, BACK_W, BAR_H);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t(item < 0 ? "Pick something for your back" : Back.NAMES[item]), BACK_X + 18f, mid - 10f, ui.m(INK), s(16f));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t(item < 0 ? "One thing at a time, only you see it" : BACK_ABOUT[item]), BACK_X + 18f, mid + 11f, ui.m(MUTED), s(12f));
        if (item >= 0) ui.cfgButton(ctx, "cosOff", Lang.t("Take off"), BACK_X + BACK_W - 102f, mid - 14f, 86f, false, false, null, mx, my, dt, () -> hang(-1));
        y += BAR_H + CARD_GAP;
        float w = (BACK_W - CARD_GAP * (BACK_COLUMNS - 1)) / BACK_COLUMNS;
        for (int i = 0; i < Back.NAMES.length; i++) {
            int one = i;
            Identifier picture = Photos.get(Back.picture(i));
            card(ctx, "back" + i, Lang.t(Back.NAMES[i]), item == i, BACK_X + i % BACK_COLUMNS * (w + CARD_GAP), y + i / BACK_COLUMNS * (CARD_H + CARD_GAP), w, mx, my, dt,
                    () -> hang(item == one ? -1 : one), (px, py, tint) -> {
                        if (picture != null) ImgSdf.draw(ctx, picture, px - 65f, py - 45.5f, 130f, 91f, 0f, tint);
                    });
        }
    }

    private static void hang(int item) {
        Back.wear(item);
        ToggleSound.play(item >= 0);
    }

    // ── Skins and capes ───────────────────────────────────────────────

    private static final float SIDE_W = 200f, SIDE_GAP = 16f, STUDIO_X = gridX + SIDE_W + SIDE_GAP, STUDIO_W = gridW - SIDE_W - SIDE_GAP;
    private static final int STUDIO_COLUMNS = 6;
    private static final float STUDIO_CARD = (STUDIO_W - CARD_GAP * (STUDIO_COLUMNS - 1)) / STUDIO_COLUMNS;

    private float studioHeight(boolean cape) {
        float row = CARD_H + CARD_GAP;
        int used = (cape ? 2 : 1) + Cosmetics.recent(cape).size(), game = cape ? Cosmetics.PRESETS.size() : Cosmetics.DEFAULTS.size();
        return BAR_H + 2f * HEAD + (rows(used, STUDIO_COLUMNS) + rows(game, STUDIO_COLUMNS)) * row;
    }

    /** You on the left, on the right everything you can put on. */
    private void studio(GuiGraphicsExtractor ctx, boolean cape, float mx, float my, float dt) {
        String now = cape ? Cosmetics.capeSource() : Cosmetics.skinSource();
        side(ctx, SIDE_W, mx, my, dt);
        float x = STUDIO_X, y = LIST_TOP - ui.scrollAnim.get();
        own(ctx, cape, x, y, mx, my, dt);
        y += BAR_H;

        head(ctx, Lang.t("Yours"), x, y);
        y += HEAD;
        int i = 0;
        Cosmetics.Look mine = cape ? Cosmetics.ownCape() : Cosmetics.ownSkin();
        spot(ctx, cape, "own", i++, Lang.t(cape ? "My cape" : "My skin"), now.isEmpty(), y, mx, my, dt, () -> put(cape, "", null), mine, cape && mine == null);
        if (cape) {
            boolean none = now.equals(Cosmetics.NO_CAPE);
            spot(ctx, true, "none", i++, Lang.t("No cape"), none, y, mx, my, dt, () -> put(true, none ? "" : Cosmetics.NO_CAPE, null), null, true);
        }
        for (Cosmetics.Recent recent : List.copyOf(Cosmetics.recent(cape))) {
            boolean on = now.equals(recent.source());
            spot(ctx, cape, recent.source(), i++, recent.name(), on, y, mx, my, dt,
                    () -> put(cape, on ? "" : recent.source(), recent.name()), Cosmetics.look(cape, recent.source()), false);
        }
        y += rows(i, STUDIO_COLUMNS) * (CARD_H + CARD_GAP);

        head(ctx, Lang.t(cape ? "Given away by Mojang" : "From Minecraft"), x, y);
        y += HEAD;
        i = 0;
        if (cape) {
            for (Cosmetics.Preset preset : Cosmetics.PRESETS) {
                boolean on = Cosmetics.isSelected(preset), seen = shown(i, y);
                Identifier texture = seen ? Cosmetics.presetTexture(preset) : null;
                spot(ctx, true, preset.id(), i++, preset.name(), on, y, mx, my, dt, () -> {
                    if (on) Cosmetics.setCape("");
                    else Cosmetics.setCape(preset);
                    ToggleSound.play(!on);
                }, texture == null ? null : new Cosmetics.Look(texture, false), false);
            }
        } else {
            for (String name : Cosmetics.DEFAULTS) {
                String source = Cosmetics.defaultSource(name);
                boolean on = now.equals(source);
                spot(ctx, false, name, i++, name, on, y, mx, my, dt, () -> put(false, on ? "" : source, null), Cosmetics.defaultLook(name), false);
            }
        }
    }

    private void head(GuiGraphicsExtractor ctx, String title, float x, float y) {
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, title, x + 6f, y + HEAD / 2f + 2f, ui.m(INK), s(16f));
    }

    private static float spotY(int i, float y) {
        return y + i / STUDIO_COLUMNS * (CARD_H + CARD_GAP);
    }

    private static boolean shown(int i, float y) {
        return spotY(i, y) + CARD_H > LIST_TOP - 8f && spotY(i, y) < LIST_BOTTOM + 8f;
    }

    private void spot(GuiGraphicsExtractor ctx, boolean cape, String id, int i, String name, boolean on, float y,
                      float mx, float my, float dt, Runnable click, Cosmetics.Look look, boolean nothing) {
        if (!shown(i, y)) return;
        card(ctx, (cape ? "cape" : "skin") + id, name, on, STUDIO_X + i % STUDIO_COLUMNS * (STUDIO_CARD + CARD_GAP), spotY(i, y), STUDIO_CARD,
                mx, my, dt, click, (px, py, tint) -> {
                    if (look == null) {
                        if (cape) RenderUtils.border(ctx, px - 25f, py - 40f, 50f, 80f, 4f, ui.m(0x3CFFFFFF));
                        if (cape && nothing) RenderUtils.drawClearIcon(ctx, px, py, ui.m(MUTED));
                    } else if (cape) {
                        cloth(ctx, look.id(), px, py, tint);
                    } else {
                        figure(ctx, look, px, py, 3f, tint);
                    }
                });
    }

    /** The outside of a cape. */
    private static void cloth(GuiGraphicsExtractor ctx, Identifier texture, float cx, float cy, int tint) {
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(cx - 25f, cy - 40f);
        ctx.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 1f, 1f, 50, 80, 10, 16, 64, 32, tint);
        pose.popMatrix();
    }

    /** The front of a skin, {@code k} units for a pixel: every part, then its outer layer a little bigger. */
    private static void figure(GuiGraphicsExtractor ctx, Cosmetics.Look look, float cx, float cy, float k, int tint) {
        int arm = look.slim() ? 3 : 4;
        int[][] parts = {
                {4, 20, 4, 12, -4, 20, 4, 36}, {20, 52, 4, 12, 0, 20, 4, 52},
                {20, 20, 8, 12, -4, 8, 20, 36},
                {44, 20, arm, 12, -4 - arm, 8, 44, 36}, {36, 52, arm, 12, 4, 8, 52, 52},
                {8, 8, 8, 8, -4, 0, 40, 8}};
        for (int layer = 0; layer < 2; layer++) {
            for (int[] p : parts) {
                float grow = layer == 0 ? 1f : 1f + (p[3] == 8 ? 1f : .5f) / 8f;
                var pose = ctx.pose();
                pose.pushMatrix();
                pose.translate(cx + (p[4] + p[2] / 2f) * k, cy + (p[5] + p[3] / 2f - 16f) * k);
                pose.scale(k * (layer == 0 ? 1f : 1f + (grow - 1f) * 8f / p[2]), k * (layer == 0 ? 1f : 1f + (grow - 1f) * 8f / p[3]));
                pose.translate(-p[2] / 2f, -p[3] / 2f);
                ctx.blit(RenderPipelines.GUI_TEXTURED, look.id(), 0, 0, layer == 0 ? p[0] : p[6], layer == 0 ? p[1] : p[7],
                        p[2], p[3], p[2], p[3], 64, 64, tint);
                pose.popMatrix();
            }
        }
    }

    /** The panel that stays while the list scrolls: how you look now. */
    private void side(GuiGraphicsExtractor ctx, float w, float mx, float my, float dt) {
        boolean cape = tab == CAPES, back = tab == BACK;
        float x = gridX, y = LIST_TOP, h = LIST_BOTTOM - LIST_TOP - 6f, cx = x + w / 2f;
        ui.moduleShadow(ctx, x, y, w, h);
        int item = Back.worn();
        String worn = back ? Lang.t(item < 0 ? "Nothing" : Back.NAMES[item]) : Cosmetics.worn(cape);
        String title = worn != null ? worn : Lang.t(cape ? "My cape" : "My skin");
        RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, Lang.t("Wearing"), cx, y + 20f, ui.m(TEXT_2), s(12f));
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(ui.textFont(), title, w - 28f, s(16f)), cx, y + 39f, ui.m(INK), s(16f));

        // the mouse turns you around
        float rest = cape || back ? 205f : -22f;
        float want = hit(mx, my, x, y + 50f, w, h - 100f) ? (cape || back ? 180f : 0f) - (mx - cx) / (w / 2f) * 170f : rest;
        float turned = Theme.guiAnimations() ? turn.update(want, dt, 9f) : want;
        float feet = y + h - (cape || back ? 34f : 62f);
        if (Minecraft.getInstance().player == null) {
            Identifier picture = back && item >= 0 ? Photos.get(Back.picture(item)) : null;
            Cosmetics.Look look = Cosmetics.ownSkin();
            if (picture != null) ImgSdf.draw(ctx, picture, cx - 150f, y + h / 2f - 85f, 300f, 210f, 0f, ui.m(0xFFFFFFFF));
            else if (look != null) figure(ctx, look, cx, feet - 100f, 6f, ui.m(0xFFFFFFFF));
        } else if (ui.settled()) {
            float[] at = ui.onScreen(cx, feet);
            var pose = ctx.pose();
            pose.pushMatrix();
            pose.identity();
            if (!back) EmotePreview.stand(ctx, at[0], at[1], 116f * at[2], turned);
            else EmotePreview.back(ctx, at[0], at[1], (Back.flies(item) ? 84f : 100f) * at[2], turned);
            pose.popMatrix();
        }
        if (tab == SKINS) {
            String[] arms = {"Arms: auto", "Arms: wide", "Arms: slim"};
            ui.cfgButton(ctx, "cosArms", Lang.t(arms[Cosmetics.model()]), x + 14f, y + h - 42f, SIDE_W - 28f, false, false, null, mx, my, dt, Cosmetics::cycleModel);
        }
    }

    /** Something that is not on the list: the name of a player or a picture from the disk. */
    private void own(GuiGraphicsExtractor ctx, boolean cape, float x, float y, float mx, float my, float dt) {
        ui.moduleShadow(ctx, x, y, STUDIO_W, BAR_H);
        float by = y + BAR_H / 2f - 14f, bx = x + 15f, fileW = Lang.polish() ? 82f : 86f;
        ui.cfgInput(ctx, cape ? F_CAPE : F_SKIN, Lang.t("Player name"), bx, by, 176f);
        bx += 184f;
        ui.cfgButton(ctx, "cosApply", Lang.t("Apply"), bx, by, 72f, true, false, null, mx, my, dt, this::applyName);
        bx += 80f;
        ui.cfgButton(ctx, "cosFile", Lang.t("From file"), bx, by, fileW, false, false, null, mx, my, dt, () -> pickFile(cape));
        bx += fileW + 8f;
        if (cape) {
            ui.cfgButton(ctx, "cosMc", "SkinMC", bx, by, 74f, false, false, null, mx, my, dt, () -> {
                net.minecraft.util.Util.getPlatform().openUri("https://skinmc.net/capes");
                Cosmetics.say(Lang.t("Download the PNG and drop it here"), false);
            });
            bx += 82f;
        }
        String status = Cosmetics.status();
        boolean error = !status.isEmpty() && Cosmetics.statusError();
        String text = status.isEmpty() ? Lang.t("or drop a .png picture here") : status;
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, RenderUtils.clip(ui.textFont(), text, x + STUDIO_W - 14f - bx - 6f, s(12.5f)), bx + 6f, y + BAR_H / 2f,
                ui.m(error ? Theme.mix(Theme.DANGER, INK, .35f) : status.isEmpty() ? MUTED : INK), s(12.5f));
    }

    private static void put(boolean cape, String source, String name) {
        if (cape) Cosmetics.setCape(source, name);
        else Cosmetics.setSkin(source, name);
        ToggleSound.play(!source.isEmpty());
    }

    /** Puts on the skin or the cape of the player typed in. */
    void applyName() {
        boolean cape = tab == CAPES;
        String name = ui.cfgText[cape ? F_CAPE : F_SKIN];
        if (name.isEmpty()) {
            Cosmetics.say(Lang.t("Type a player name first"), true);
            ui.cfgFocus(cape ? F_CAPE : F_SKIN);
            return;
        }
        ui.configInputFocused = false;
        put(cape, name, null);
    }

    /** A picture dropped onto the window. */
    void drop(Path file) {
        if (tab == SKINS || tab == CAPES) useFile(file, tab == CAPES);
    }

    private static void useFile(Path file, boolean cape) {
        try {
            String name = file.getFileName().toString().replaceFirst("\\.[A-Za-z]+$", "");
            put(cape, Cosmetics.importFile(file), name.length() > 24 ? name.substring(0, 24) : name);
        } catch (IOException e) {
            Cosmetics.say(Lang.t("That is not a PNG picture that works here"), true);
        }
    }

    private static volatile boolean picking;

    /** The system's "open file" window; it blocks, so it gets its own thread. */
    private static void pickFile(boolean cape) {
        if (picking) return;
        picking = true;
        String title = Lang.t("Choose a PNG file");
        String start = System.getProperty("user.home") + java.io.File.separator + "Downloads" + java.io.File.separator;
        Thread thread = new Thread(() -> {
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.PointerBuffer filter = stack.mallocPointer(1);
                filter.put(stack.UTF8("*.png")).flip();
                String picked = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(title, start, filter, "PNG", false);
                if (picked != null) Minecraft.getInstance().execute(() -> useFile(Path.of(picked), cape));
            } finally {
                picking = false;
            }
        }, "ghostvisuals-file-dialog");
        thread.setDaemon(true);
        thread.start();
    }

    private interface Picture {
        void draw(float cx, float cy, int tint);
    }

    /** One thing to wear: its picture, its name and a mark when it is on. A click puts it on or takes it off. */
    private void card(GuiGraphicsExtractor ctx, String id, String name, boolean worn, float x, float y, float w,
                      float mx, float my, float dt, Runnable click, Picture picture) {
        float before = ui.al;
        float in = !Theme.guiAnimations() ? 1f : easeOutN(clamp01((since(ui.contentNanos) - (y - LIST_TOP) * .25f) / 260f), 3f);
        ui.al = before * in;
        float hv = ui.anim("cos" + id, hit(mx, my, x, y, w, CARD_H), dt), on = ui.anim("cosOn" + id, worn, dt);
        ui.moduleShadow(ctx, x, y, w, CARD_H, hv, on);
        float cx = x + w / 2f, cy = y + 56f, k = (.96f + .04f * in) * (1f + .06f * hv);
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(k, k);
        picture.draw(0f, 0f, ui.m(0xFFFFFFFF));
        pose.popMatrix();
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(ui.textFont(), name, w - 16f, s(12.5f)), cx, y + CARD_H - 19f,
                ui.m(Theme.mix(TEXT_2, INK, Math.max(hv, on))), s(12.5f));
        if (on > .01f) {
            RenderUtils.border(ctx, x + 3f, y + 3f, w - 6f, CARD_H - 6f, 14f, ui.m(Theme.mulAlpha(Theme.highlight(), .8f * on)));
            RenderUtils.dot(ctx, x + w - 20f, y + 20f, 9f * on, ui.m(Theme.mulAlpha(Theme.highlight(), on)));
            RenderUtils.lucide(ctx, Msdf.CHECK, x + w - 20f, y + 20f, 11f * on,
                    ui.m(Theme.mulAlpha(Theme.isMono() ? 0xFF171717 : Theme.onAccent(), on)));
        }
        ui.cfgHits.add(new CfgHit(new float[]{x, y, w, CARD_H}, click));
        ui.al = before;
    }
}
