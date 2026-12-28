package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.cosmetics.Cosmetics;
import com.ghostvisuals.client.hud.ToggleSound;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.modules.visuals.KnifeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Locale;

import static com.ghostvisuals.client.gui.ClickGuiScreen.*;

/** The Cosmetics page of the menu: tabs on top, then a picture for everything you can wear. */
final class CosmeticsPage {
    static final int MELEE = 0, BACKPACKS = 1, WINGS = 2, CAPES = 3;
    private static final String[] TABS = {"Melee", "Backpacks", "Wings", "Capes"};
    private static final float TAB_Y = 95f, TAB_H = 36f;
    private static final float BAR_H = 58f, HEAD = 40f, CARD_GAP = 12f, CARD_H = 136f;
    private static final int KNIFE_COLUMNS = 6, CAPE_COLUMNS = 8;

    /** The tab that was open last. */
    private static int tab;

    private final ClickGuiScreen ui;
    private final Animation tabAnim = new Animation(tab);

    CosmeticsPage(ClickGuiScreen ui) {
        this.ui = ui;
    }

    static KnifeModule knives() {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module instanceof KnifeModule knife) return knife;
        }
        throw new IllegalStateException("no knives");
    }

    private static Module skins() {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module.getName().equals("SkinChanger")) return module;
        }
        throw new IllegalStateException("no SkinChanger");
    }

    void open(int tab) {
        CosmeticsPage.tab = tab;
        ui.scrollTarget = 0f;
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
            case CAPES -> BAR_H + CARD_GAP + rows(Cosmetics.PRESETS.size(), CAPE_COLUMNS) * row;
            default -> 0f;
        };
    }

    void draw(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        ui.cfgHits.clear();
        if (my < LIST_TOP - 4f || my > LIST_BOTTOM) my = -10000f;
        switch (tab) {
            case MELEE -> melee(ctx, mx, my, dt);
            case CAPES -> capes(ctx, mx, my, dt);
            default -> empty(ctx);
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
                card(ctx, "melee" + k + "_" + i, Lang.t(styles[i]), worn, cx, cy, w, mx, my, dt,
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

    private void capes(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        Module skins = skins();
        String source = Cosmetics.capeSource();
        String worn = null;
        if (skins.isEnabled() && !source.isEmpty()) {
            worn = source.equals(Cosmetics.NO_CAPE) ? Lang.t("no cape at all") : source.matches("\\w{1,16}") ? source : Lang.t("your own picture");
            for (Cosmetics.Preset preset : Cosmetics.PRESETS) if (Cosmetics.isSelected(preset)) worn = preset.name();
        }
        bar(ctx, worn, Lang.t("You are wearing your own cape, if you have one"),
                Lang.t("The capes Mojang gave away over the years"), mx, my, dt, () -> cape(null),
                Lang.t("Skin and own cape"), Lang.polish() ? 146f : 138f,
                () -> Minecraft.getInstance().gui.setScreen(new WardrobeScreen(ui)));
        float y = LIST_TOP - ui.scrollAnim.get() + BAR_H + CARD_GAP;
        float w = (gridW - CARD_GAP * (CAPE_COLUMNS - 1)) / CAPE_COLUMNS, row = CARD_H + CARD_GAP;
        for (int i = 0; i < Cosmetics.PRESETS.size(); i++) {
            Cosmetics.Preset preset = Cosmetics.PRESETS.get(i);
            float cx = gridX + i % CAPE_COLUMNS * (w + CARD_GAP), cy = y + i / CAPE_COLUMNS * row;
            if (cy + CARD_H < LIST_TOP - 8f || cy > LIST_BOTTOM + 8f) continue;
            boolean on = skins.isEnabled() && Cosmetics.isSelected(preset);
            Identifier texture = Cosmetics.presetTexture(preset);
            card(ctx, "cape" + i, preset.name(), on, cx, cy, w, mx, my, dt, () -> cape(on ? null : preset), (px, py, tint) -> {
                if (texture == null) {
                    RenderUtils.rounded(ctx, px - 25f, py - 40f, 50f, 80f, 3f, ui.m(0x18FFFFFF));
                    return;
                }
                var pose = ctx.pose();
                pose.pushMatrix();
                pose.translate(px - 25f, py - 40f);
                ctx.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 1f, 1f, 50, 80, 10, 16, 64, 32, tint);
                pose.popMatrix();
            });
        }
    }

    private static void cape(Cosmetics.Preset preset) {
        if (preset == null) {
            Cosmetics.setCape("");
        } else {
            skins().setEnabled(true);
            Cosmetics.setCape(preset);
        }
        ToggleSound.play(preset != null);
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

    private void empty(GuiGraphicsExtractor ctx) {
        float cx = gridX + gridW / 2f, cy = (LIST_TOP + LIST_BOTTOM) / 2f - 20f;
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t(tab == WINGS ? "No wings yet" : "No backpacks yet"), cx, cy, ui.m(INK), s(20f));
        RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, Lang.t("They will show up here in one of the next versions"), cx, cy + 26f, ui.m(MUTED), s(13f));
    }
}
