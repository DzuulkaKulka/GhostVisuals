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
    private record Row(ItemStack stack, Identifier sprite, Component label, String time) {}
    private final List<Row> rows = new ArrayList<>();
    private final boolean effects;
    private static final Map<Identifier,ItemStack> used = new LinkedHashMap<>();
    private static ItemCooldowns owner;
    private static final Map<Identifier,ItemStack> seen = new LinkedHashMap<>();
    private static final Map<Identifier,Component> names = new HashMap<>();
    private int learned = -1;
    private final Map<Identifier,ItemStack> active = new HashMap<>();
    private ItemCooldowns previous;
    /** Cooldowns only: one list, or a small tile of its own for every item. */
    private ModeSetting style, direction;
    private static final float TILE = 24f, TILE_H = 30f, GAP = 1.5f;

    public Timers(BooleanSetting vis, boolean effects) {
        super(effects ? "effects" : "cooldowns", effects ? "Potion Effects" : "Cooldowns",
                vis, H.LEFT, V.CENTER, 7, effects ? -38 : 20, null);
        this.effects = effects;
        if (!effects) {
            style = option(new ModeSetting("Style", new String[] { "List", "Tiles" }, 0));
            direction = option(new ModeSetting("Direction", new String[] { "Row", "Column" }, 0)).showWhen(this::tiles);
        }
    }

    private boolean tiles() {
        return style != null && style.getIndex() == 1;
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

    private static void learn(ItemCooldowns cd, ItemStack stack) {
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
                e.isInfiniteDuration() ? "\u221e" : sec/60 + ":" + (sec%60 < 10 ? "0" : "") + sec%60));
    }

    private void cooldowns(Minecraft mc) {
        var player = mc.player;
        var cd = player.getCooldowns();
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
                    tenths/10 + "." + tenths%10 + "s"));
        });
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        rows.clear();
        if (mc.player != null) {
            if (effects) mc.player.getActiveEffects().forEach(this::effect);
            else cooldowns(mc);
        }
        if (editor && rows.isEmpty()) {
            if (effects) effect(new MobEffectInstance(MobEffects.SPEED, 1200, 1));
            else {
                var pearl = Items.ENDER_PEARL.getDefaultInstance();
                rows.add(new Row(pearl, null, pearl.getHoverName(), "1.0s"));
                if (tiles()) {
                    var apple = Items.GOLDEN_APPLE.getDefaultInstance();
                    var shield = Items.SHIELD.getDefaultInstance();
                    rows.add(new Row(apple, null, apple.getHoverName(), "5.0s"));
                    rows.add(new Row(shield, null, shield.getHoverName(), "3.5s"));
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
            h += 18;
        }
        if (h > 0) h += 4;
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
                ctx.item(row.stack, 0, 0);
                pose.popMatrix();
                HudStyle.text(ctx, com.ghostvisuals.client.gui.Msdf.Face.MEDIUM, row.time,
                        tx + (TILE - HudStyle.width(com.ghostvisuals.client.gui.Msdf.Face.MEDIUM, row.time, 7.5f)) / 2f,
                        ty + 24f, HudStyle.a(0xffb7dafa, alpha), 7.5f);
                if (column()) ty += TILE_H + GAP;
                else tx += TILE + GAP;
            }
            return;
        }
        HudStyle.panel(ctx,x,y,w,h,alpha);
        int top = Math.round(y)+3, left = Math.round(x)+4;
        for (Row row : rows) {
            if (row.sprite != null) ctx.blitSprite(RenderPipelines.GUI_TEXTURED,row.sprite,left,top,16,16);
            else ctx.item(row.stack,left,top);
            ctx.text(font,row.label,left+19,top+4,0xffffffff,false);
            ctx.text(font,row.time,Math.round(x+w)-6-font.width(row.time),top+4,0xffb7dafa,false);
            top += 18;
        }
    }
}
