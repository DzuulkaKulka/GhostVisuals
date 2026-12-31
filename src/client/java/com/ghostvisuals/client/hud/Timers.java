package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.mixin.*;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.effect.*;
import java.util.*;

public final class Timers extends HudElement {
    private record Row(ItemStack stack, Identifier sprite, Component label, String time, int level) {}
    private final List<Row> rows = new ArrayList<>();
    private final boolean effects;
    private static final Map<Identifier,ItemStack> used = new LinkedHashMap<>();
    private static ItemCooldowns owner;
    private final Map<Identifier,ItemStack> seen = new LinkedHashMap<>();
    private java.lang.ref.WeakReference<Object> seenLevel = new java.lang.ref.WeakReference<>(null);
    private static final Map<Identifier,Component> names = new HashMap<>();
    private int learned = -1;
    private final Map<Identifier,ItemStack> active = new HashMap<>();
    private ItemCooldowns previous;
    /** One list, or a tile of its own for every entry: small with the icon and time, or wide with the name too. */
    private final ModeSetting style = option(new ModeSetting("Style", new String[] { "List", "Icon tiles", "Named tiles" }, 0));
    private final ModeSetting direction = option(new ModeSetting("Direction", new String[] { "Row", "Column" }, 0)).showWhen(this::tiles);
    private static final float TILE = 24f, TILE_H = 30f, GAP = HudStyle.TILE_GAP, NAMED_H = 20f, NAMED_GAP = 2f;

    public Timers(BooleanSetting vis, boolean effects) {
        super(effects ? "effects" : "cooldowns", effects ? "Potion Effects" : "Cooldowns",
                vis, H.LEFT, V.CENTER, 7, effects ? -38 : 20, null);
        this.effects = effects;
    }

    private boolean tiles() {
        return style.getIndex() == 1;
    }

    private boolean named() {
        return style.getIndex() == 2;
    }

    private boolean column() {
        return direction.getIndex() == 1;
    }

    public static void remember(ItemCooldowns cd, ItemStack stack) {
        if (stack.isEmpty() || cd.isOnCooldown(stack)) return;
        if (owner != cd) { used.clear(); owner = cd; }
        used.put(cd.getCooldownGroup(stack), stack.copy());
        if (used.size() > 64) used.remove(used.keySet().iterator().next());
    }

    /** Servers give their items cooldown groups of their own, and may start one for an item that the player does not have. */
    private void learn(Minecraft mc, ItemCooldowns cd) {
        if (mc.player.tickCount / 10 == learned) return;
        learned = mc.player.tickCount / 10;
        for (var slot : mc.player.containerMenu.slots) learn(cd, slot.getItem());
        for (var p : mc.level.players()) {
            learn(cd, p.getMainHandItem());
            learn(cd, p.getOffhandItem());
        }
    }

    private void learn(ItemCooldowns cd, ItemStack stack) {
        if (stack.isEmpty()) return;
        var group = cd.getCooldownGroup(stack);
        if (seen.containsKey(group) || group.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return;
        seen.put(group, stack.copy());
        if (seen.size() > 256) seen.remove(seen.keySet().iterator().next());
    }

    /** A readable name from a group such as server:item/fire_wand; some servers write the last part in hex. */
    static Component name(Identifier id) {
        String s = id.getPath();
        s = s.substring(s.lastIndexOf('/') + 1);
        if (s.length() >= 6 && s.length() % 2 == 0 && s.matches("[0-9a-f]+")) {
            String text = new String(HexFormat.of().parseHex(s), java.nio.charset.StandardCharsets.UTF_8);
            s = text.matches("[\\p{L}\\p{N} _.:/-]+") ? text.substring(Math.max(text.lastIndexOf('/'), text.lastIndexOf(':')) + 1) : "";
        }
        var out = new StringBuilder();
        for (String word : s.split("[ _.-]+")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        // Random ids say nothing to a player.
        boolean random = out.length() == 0 || out.length() > 32 || out.toString().matches("(?i)[0-9a-f ]*[0-9][0-9a-f ]*");
        return Component.literal(random ? "Cooldown" : out.toString());
    }

    private void effect(MobEffectInstance e) {
        var label = Component.translatable(e.getDescriptionId());
        if (e.getAmplifier() > 0) label.append(" " + (e.getAmplifier()+1));
        int sec = (int)Math.ceil(e.getDuration()/20d);
        rows.add(new Row(null, net.minecraft.client.gui.Hud.getMobEffectSprite(e.getEffect()), label,
                e.isInfiniteDuration() ? "\u221e" : sec/60 + ":" + (sec%60 < 10 ? "0" : "") + sec%60, e.getAmplifier() + 1));
    }

    private void cooldowns(Minecraft mc) {
        var player = mc.player;
        var cd = player.getCooldowns();
        // Respawning can replace the cooldown manager without changing the world.
        if (seenLevel.get() != mc.level) {
            seenLevel = new java.lang.ref.WeakReference<>(mc.level);
            seen.clear();
            active.clear();
            learned = -1;
        }
        if (previous != cd) { active.clear(); previous = cd; }
        var view = (CooldownView) cd;
        var map = view.ghostvisuals$entries();
        learn(mc, cd);
        active.keySet().retainAll(map.keySet());
        map.forEach((id, instance) -> {
            int ticks = ((CooldownEnd) instance).ghostvisuals$end() - view.ghostvisuals$tick();
            if (ticks <= 0) return;
            ItemStack stack = active.get(id);
            if (stack == null) {
                if (owner == cd) stack = used.remove(id);
                var inv = player.getInventory();
                for (int i = -2; stack == null && i < inv.getContainerSize(); i++) {
                    var candidate = i == -2 ? player.getMainHandItem() : i == -1 ? player.getOffhandItem() : inv.getItem(i);
                    if (!candidate.isEmpty() && cd.getCooldownGroup(candidate).equals(id)) stack = candidate.copy();
                }
                if (stack == null) stack = seen.get(id);
                if (stack == null) {
                    var item = BuiltInRegistries.ITEM.getValue(id);
                    if (item != null && item != Items.AIR) stack = item.getDefaultInstance();
                }
                if (stack != null) active.put(id, stack);
            }
            int tenths = (ticks+1)/2;
            rows.add(new Row(stack == null ? Items.CLOCK.getDefaultInstance() : stack, null,
                    stack == null ? names.computeIfAbsent(id, Timers::name) : stack.getHoverName(),
                    tenths/10 + "." + tenths%10 + "s", 0));
        });
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        rows.clear();
        if (mc.player != null) {
            if (effects) mc.player.getActiveEffects().forEach(this::effect);
            else cooldowns(mc);
        }
        if (editor && rows.isEmpty()) {
            if (effects) {
                effect(new MobEffectInstance(MobEffects.SPEED, 1200, 1));
                if (style.getIndex() != 0) {
                    effect(new MobEffectInstance(MobEffects.STRENGTH, 1800, 0));
                    effect(new MobEffectInstance(MobEffects.REGENERATION, 600, 0));
                }
            }
            else {
                var pearl = Items.ENDER_PEARL.getDefaultInstance();
                rows.add(new Row(pearl, null, pearl.getHoverName(), "1.0s", 0));
                if (style.getIndex() != 0) {
                    var apple = Items.GOLDEN_APPLE.getDefaultInstance();
                    var shield = Items.SHIELD.getDefaultInstance();
                    rows.add(new Row(apple, null, apple.getHoverName(), "5.0s", 0));
                    rows.add(new Row(shield, null, shield.getHoverName(), "3.5s", 0));
                }
            }
        }
        w = h = 0;
        if (tiles()) {
            int n = rows.size();
            if (n > 0) {
                w = column() ? TILE : n * TILE + (n - 1) * GAP;
                h = column() ? n * TILE_H + (n - 1) * GAP : TILE_H;
            }
            runtimeScale = 1f;
            return;
        }
        for (Row row : rows) {
            w = Math.max(w, 36 + mc.font.width(row.label) + mc.font.width(row.time));
            h += named() ? NAMED_H + NAMED_GAP : 18;
        }
        if (h > 0) h += named() ? -NAMED_GAP : 4;
        runtimeScale = Math.min(.8f, (mc.getWindow().getGuiScaledWidth() - 8f) / (Math.max(1f, w) * scale));
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        var font = Minecraft.getInstance().font;
        if (tiles()) {
            float tx = x, ty = y;
            for (Row row : rows) {
                HudStyle.surface(ctx, tx, ty, TILE, TILE_H, 5f, HudStyle.PANEL, alpha);
                var pose = ctx.pose();
                pose.pushMatrix();
                pose.translate(tx + TILE / 2f - 8f, ty + 2f);
                icon(ctx, row, 0, 0);
                // without the name the level has to be readable on the icon
                if (row.level > 1) {
                    String level = Integer.toString(row.level);
                    ctx.text(font, level, 17 - font.width(level), 9, HudStyle.a(0xffffffff, alpha), true);
                }
                pose.popMatrix();
                if (row.time.equals("\u221e")) {
                    pose.pushMatrix();
                    pose.translate(tx + (TILE - font.width(row.time)) / 2f, ty + 20f);
                    ctx.text(font, row.time, 0, 0, HudStyle.a(0xffb7dafa, alpha), false);
                    pose.popMatrix();
                } else {
                    var face = com.ghostvisuals.client.gui.Msdf.Face.MEDIUM;
                    float em = Math.min(7.5f, (TILE - 3f) / HudStyle.width(face, row.time, 1f));
                    HudStyle.text(ctx, face, row.time, tx + (TILE - HudStyle.width(face, row.time, em)) / 2f,
                            ty + 24f, HudStyle.a(0xffb7dafa, alpha), em);
                }
                if (column()) ty += TILE_H + GAP;
                else tx += TILE + GAP;
            }
            return;
        }
        if (named()) {
            var pose = ctx.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            for (Row row : rows) {
                HudStyle.tile(ctx, 0, 0, w, NAMED_H, alpha);
                line(ctx, font, row, 4, 2, (int) w - 6);
                pose.translate(0, NAMED_H + NAMED_GAP);
            }
            pose.popMatrix();
            return;
        }
        HudStyle.panel(ctx,x,y,w,h,alpha);
        int top = Math.round(y)+3, left = Math.round(x)+4;
        for (Row row : rows) {
            line(ctx, font, row, left, top, Math.round(x+w)-6);
            top += 18;
        }
    }

    private static void icon(GuiGraphicsExtractor ctx, Row row, int x, int y) {
        if (row.sprite != null) ctx.blitSprite(RenderPipelines.GUI_TEXTURED, row.sprite, x, y, 16, 16);
        else ctx.item(row.stack, x, y);
    }

    /** The icon on the left, then the name, and the time ending at {@code right}. */
    private static void line(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, Row row, int left, int top, int right) {
        icon(ctx, row, left, top);
        ctx.text(font, row.label, left + 19, top + 4, 0xffffffff, false);
        ctx.text(font, row.time, right - font.width(row.time), top + 4, 0xffb7dafa, false);
    }
}
