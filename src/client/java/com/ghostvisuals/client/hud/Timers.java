package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.mixin.*;
import com.ghostvisuals.client.module.setting.BooleanSetting;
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
    private final Map<Identifier,ItemStack> active = new HashMap<>();
    private ItemCooldowns previous;

    public Timers(BooleanSetting vis, boolean effects) {
        super(effects ? "effects" : "cooldowns", effects ? "Potion Effects" : "Cooldowns",
                vis, H.LEFT, V.CENTER, 7, effects ? -38 : 20, null);
        this.effects = effects;
    }

    public static void remember(ItemCooldowns cd, ItemStack stack) {
        if (stack.isEmpty() || cd.isOnCooldown(stack)) return;
        if (owner != cd) { used.clear(); owner = cd; }
        used.put(cd.getCooldownGroup(stack), stack.copy());
        if (used.size() > 64) used.remove(used.keySet().iterator().next());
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
                if (stack == null) {
                    var item = BuiltInRegistries.ITEM.getValue(id);
                    stack = item == null ? ItemStack.EMPTY : item.getDefaultInstance();
                }
                active.put(id, stack);
            }
            int tenths = (ticks+1)/2;
            rows.add(new Row(stack, null, stack.isEmpty() ? Component.literal(id.getPath()) : stack.getHoverName(),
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
            }
        }
        w = h = 0;
        for (Row row : rows) {
            w = Math.max(w, 36 + mc.font.width(row.label) + mc.font.width(row.time));
            h += 18;
        }
        if (h > 0) h += 4;
        runtimeScale = Math.min(.8f, (mc.getWindow().getGuiScaledWidth() - 8f) / (Math.max(1f, w) * scale));
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        var font = Minecraft.getInstance().font;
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
