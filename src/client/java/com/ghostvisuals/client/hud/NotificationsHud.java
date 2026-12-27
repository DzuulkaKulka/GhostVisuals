package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Notifications as a stack of cards: they slide in from the nearest screen edge, push each other along and
 * leave when their time is up. The newest card sits next to the edge the element is anchored to.
 */
public final class NotificationsHud extends HudElement {

    private static final float CARD_W = 132f, COMPACT_W = 104f, GAP = 4f;

    private static final class Card {
        Notifications.Note note;
        final Spring in = new Spring(0f), at = new Spring(0f);
        boolean leaving, placed;
        /** When the card came or changed; restarts the glow. */
        long changed = System.nanoTime();

        Card(Notifications.Note note) {
            this.note = note;
            in.tune(.5f, .78f);
            at.tune(.42f, .82f);
        }
    }

    private final ModeSetting style = option(new ModeSetting("Style", new String[]{"Cards", "Compact"}, 0));
    private final NumberSetting max = option(new NumberSetting("Max shown", 3f, 1f, 6f, 1f, ""));
    private final NumberSetting duration = option(new NumberSetting("Duration", 3f, 1f, 8f, .5f, " s"));
    private final BooleanSetting modules = option(new BooleanSetting("Module toggles", true));
    private final BooleanSetting durability = option(new BooleanSetting("Durability alert", true));
    private final NumberSetting below;

    /** Newest first. */
    private final List<Card> cards = new ArrayList<>();
    private List<Card> samples;
    private long seen;

    public NotificationsHud(BooleanSetting visible, Island island) {
        super("notifications", "Notifications", visible, H.RIGHT, V.BOTTOM, 6f, 32f, null); // clear of the editor buttons
        // the island has its own limit; this one only matters when the island does not watch the armor
        below = option(new NumberSetting("Alert below", 5f, 1f, 50f, 1f, "%"))
                .showWhen(() -> durability.get() && !island.watchesArmor());
    }

    /** Durability (0..1) under which a piece of armor raises a note, 0 when this element does not want any. */
    float durabilityLimit() {
        return isShown() && durability.get() ? below.get() / 100f : 0f;
    }

    private boolean compact() {
        return style.getIndex() == 1;
    }

    private float cardH() {
        return compact() ? 17f : 28f;
    }

    @Override
    public void measure(Minecraft mc, boolean editor) {
        int slots = Math.round(max.get());
        w = compact() ? COMPACT_W : CARD_W;
        h = slots * (cardH() + GAP) - GAP;
        if (editor) return;
        for (Notifications.Note n : Notifications.since(seen)) {
            seen = n.serial();
            if (n.elapsedMs() < 1000f && wants(n)) push(n);
        }
        int live = 0;
        for (Card card : cards) {
            if (card.note.elapsedMs() > duration.get() * 1000f || !card.leaving && live >= slots) card.leaving = true;
            if (!card.leaving) live++;
        }
        cards.removeIf(card -> card.leaving && card.in.get() < .02f);
    }

    private boolean wants(Notifications.Note n) {
        return switch (n.kind()) {
            case MODULE -> modules.get();
            case DURABILITY -> durability.get();
            default -> true;
        };
    }

    private void push(Notifications.Note n) {
        for (Card card : cards) {
            if (card.leaving || !card.note.key().equals(n.key())) continue;
            card.note = n;
            card.changed = System.nanoTime();
            return;
        }
        cards.addFirst(new Card(n));
    }

    private List<Card> samples() {
        if (samples == null) {
            samples = new ArrayList<>();
            samples.add(sample(Notifications.Kind.MODULE, "TargetEffects", Lang.t("Enabled"), Msdf.EYE, true, -1f));
            samples.add(sample(Notifications.Kind.DURABILITY, Lang.t("Chestplate"), Lang.t("Low durability"), Msdf.SHIELD, false, .04f));
            samples.add(sample(Notifications.Kind.MODULE, "AlwaysSprint", Lang.t("Disabled"), Msdf.MOVE, false, -1f));
            samples.add(sample(Notifications.Kind.BLOCKED, "AimAssist", Lang.t("Blocked by Safe mode"), Msdf.LOCK, false, -1f));
            samples.add(sample(Notifications.Kind.MODULE, "JumpCircles", Lang.t("Enabled"), Msdf.EYE, true, -1f));
            samples.add(sample(Notifications.Kind.INFO, Lang.t("Configs"), Lang.t("Config saved"), Msdf.INFO, false, -1f));
        }
        return samples;
    }

    private static Card sample(Notifications.Kind kind, String title, String sub, int icon, boolean positive, float value) {
        return new Card(Notifications.note(kind, title, title, sub, icon, positive, value, 0L));
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        float ch = cardH(), step = ch + GAP;
        boolean up = va == V.BOTTOM;
        List<Card> list = editor ? samples() : cards;
        int count = editor ? Math.min(list.size(), Math.round(max.get())) : list.size(), slot = 0;
        for (int i = 0; i < count; i++) {
            Card card = list.get(i);
            float target = slot * step;
            if (!card.leaving) slot++;
            if (!card.placed || editor) {
                card.at.set(target);
                card.placed = true;
            }
            float at = card.at.update(target, dt), in = editor ? 1f : card.in.update(card.leaving ? 0f : 1f, dt);
            float a = alpha * Math.clamp(in * 1.35f, 0f, 1f);
            if (a <= .02f) continue;
            float cy = (up ? y + h - ch - at : y + at) + ch / 2f, away = 1f - in;
            var pose = ctx.pose();
            pose.pushMatrix();
            float slide = ha == H.RIGHT ? w * .55f : ha == H.LEFT ? -w * .55f : 0f;
            pose.translate(x + w / 2f + slide * away, cy + (ha == H.CENTER ? (up ? 10f : -10f) * away : 0f));
            float s = 1f - .12f * Math.max(0f, away);
            pose.scale(s, s);
            pose.translate(-w / 2f, -ch / 2f);
            float left = editor ? .7f - i * .13f : 1f - Math.min(1f, card.note.elapsedMs() / (duration.get() * 1000f));
            card(ctx, card, ch, left, editor ? 1f : Math.min(1f, (System.nanoTime() - card.changed) / 6.5e8f), a);
            pose.popMatrix();
        }
    }

    private void card(GuiGraphicsExtractor ctx, Card card, float ch, float left, float age, float a) {
        Notifications.Note note = card.note;
        boolean small = compact();
        int color = NoteArt.color(note);
        float r = small ? ch / 2f : 9f, mid = ch / 2f;
        RenderUtils.shadow(ctx, 0f, 0f, w, ch, r, 7, 0x000000, .24f * a);
        HudStyle.surface(ctx, 0f, 0f, w, ch, r, HudStyle.PANEL, a);
        // a coloured light that starts at the icon and fades along the card; brighter right after a change
        float flash = 1f - NoteArt.ease(age);
        com.ghostvisuals.client.gui.Sdf.drawH(ctx, 0f, 0f, w, ch, r, HudStyle.a(color, a * (.15f + .2f * flash)),
                HudStyle.a(color, a * .22f * flash));

        float end = w - (small ? 7f : 9f);
        if (small) {
            NoteArt.ring(ctx, mid, mid, 5.6f, 1f, left, color, a);
            NoteArt.icon(ctx, note, mid, mid, 6.4f, color, a);
        } else {
            float tile = 18f, tx = 5f, ty = mid - tile / 2f;
            RenderUtils.rounded(ctx, tx, ty, tile, tile, 5.5f, HudStyle.a(color, a * .22f));
            RenderUtils.border(ctx, tx, ty, tile, tile, 5.5f, HudStyle.a(color, a * .30f), .6f);
            NoteArt.icon(ctx, note, tx + tile / 2f, mid, 10f, color, a);
        }

        if (note.kind() == Notifications.Kind.MODULE) {
            float tw = small ? 14f : 18f;
            NoteArt.toggle(ctx, end - tw, mid, tw, small ? 8f : 10f, NoteArt.flip(note), a);
            end -= tw + 5f;
        } else if (note.kind() == Notifications.Kind.DURABILITY) {
            String value = NoteArt.percent(note);
            float em = small ? 7.5f : 10f, tw = HudStyle.width(Msdf.Face.MEDIUM, value, em);
            HudStyle.text(ctx, Msdf.Face.MEDIUM, value, end - tw, mid, HudStyle.a(color, a), em);
            end -= tw + 5f;
        }

        if (small) {
            NoteArt.text(ctx, Msdf.Face.MEDIUM, note.title(), 17f, mid, end - 17f, 7f, HudStyle.INK, a);
            return;
        }
        float x = 28f;
        NoteArt.text(ctx, Msdf.Face.MEDIUM, note.title(), x, 10f, end - x, 7.5f, HudStyle.INK, a);
        if (note.kind() == Notifications.Kind.DURABILITY) NoteArt.gauge(ctx, x, 18.7f, end - x - 4f, 2.4f, note.value(), color, a);
        else NoteArt.text(ctx, Msdf.Face.REGULAR, note.sub(), x, 18.6f, end - x, 6f, NoteArt.SUB, a);
        // time left, along the bottom edge
        float bar = (w - 20f) * left;
        if (bar > 1f) RenderUtils.rounded(ctx, 10f, ch - 2.1f, bar, .9f, .45f, HudStyle.a(color, a * .75f));
    }
}
