package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ArmorHud extends HudElement {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final ItemStack[] worn = new ItemStack[4];
    // Created lazily: item components are not bound yet when the HUD is constructed at startup.
    private ItemStack[] preview;
    private float stripW, stripH;

    ArmorHud(BooleanSetting visible) {
        super("armorhud", "Armor HUD", visible, H.CENTER, V.BOTTOM, 0, 62, null);
    }

    static boolean equipped(ItemStack[] items) {
        for (ItemStack item : items) if (!item.isEmpty()) return true;
        return false;
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        w = h = 0;
        if (mc.player == null) return;
        for (int i = 0; i < 4; i++) worn[i] = mc.player.getItemBySlot(SLOTS[i]);
        if (!equipped(worn)) {
            if (!editor && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) return;
            if (preview == null) preview = new ItemStack[]{new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE),
                    new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS)};
            System.arraycopy(preview, 0, worn, 0, 4);
        }
        w = stripW = width(worn, false);
        h = stripH = height(worn);
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        strip(ctx, worn, x, y, alpha, 1f, 16f, false);
    }

    static boolean damaged(ItemStack item) {
        return !item.isEmpty() && item.isDamageableItem() && item.getMaxDamage() > 0 && item.getDamageValue() > 0;
    }

    private static final float TILE = 20f, GAP = 1.5f;

    static float width(ItemStack[] items, boolean tiled) {
        int slots = 0;
        for (ItemStack item : items) if (!item.isEmpty()) slots++;
        if (slots == 0) return 0f;
        return tiled ? slots * TILE + (slots - 1) * GAP : slots * 19f + 4f;
    }

    /** Slim strip: just the items, plus a thin bar row only when something is damaged. */
    static float height(ItemStack[] items) {
        for (ItemStack item : items) if (damaged(item)) return 23f;
        return 20f;
    }

    static void strip(GuiGraphicsExtractor ctx, ItemStack[] items, float x, float y, float alpha, float scale, float size, boolean tiled) {
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        float rowHeight = height(items);
        if (!tiled) HudStyle.panel(ctx, 0, 0, width(items, false), rowHeight, alpha);
        float step = 19f;
        int visible = 0;
        for (int i = 0; i < items.length; i++) {
            ItemStack item = items[i];
            if (item.isEmpty()) continue;
            float cx;
            if (tiled) {
                float tileX = visible * (TILE + GAP);
                HudStyle.surface(ctx, tileX, 0, TILE, rowHeight, 5f, HudStyle.PANEL, alpha);
                cx = tileX + TILE / 2f;
            } else {
                cx = 2f + (visible + .5f) * step;
            }
            visible++;
            pose.pushMatrix();
            pose.translate(cx - size / 2, 2);
            pose.scale(size / 16, size / 16);
            ctx.item(item, 0, 0);
            pose.popMatrix();
            if (item.getCount() > 1) {
                String count = Integer.toString(item.getCount());
                float em = 6.5f, tw = HudStyle.width(Msdf.Face.MEDIUM, count, em);
                float tx = cx + size / 2 - tw + 1f;
                HudStyle.text(ctx, Msdf.Face.MEDIUM, count, tx + .6f, 15.1f, HudStyle.a(0xff000000, alpha), em);
                HudStyle.text(ctx, Msdf.Face.MEDIUM, count, tx, 14.5f, HudStyle.a(0xffffffff, alpha), em);
            }
            if (!damaged(item)) continue;
            int max = item.getMaxDamage();
            float fraction = Math.clamp((max - item.getDamageValue()) / (float)max, 0f, 1f);
            float width = 14f;
            float left = cx - width * .5f;
            RenderUtils.rounded(ctx, left, 19.5f, width, 2, 1, HudStyle.a(0x60000000, alpha));
            if (fraction > 0) {
                float fill = Math.max(1f, width * fraction);
                RenderUtils.rounded(ctx, left, 19.5f, fill, 2, Math.min(1f, fill / 2),
                        HudStyle.a(0xff000000 | item.getBarColor(), alpha));
            }
        }
        pose.popMatrix();
    }
}
