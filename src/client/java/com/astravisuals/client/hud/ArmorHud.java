package com.astravisuals.client.hud;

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
    static final float WIDTH = 115, HEIGHT = 32;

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
        w = WIDTH;
        h = HEIGHT;
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        strip(ctx, worn, x, y, alpha, 1f, 16f);
    }

    static void strip(GuiGraphicsExtractor ctx, ItemStack[] items, float x, float y, float alpha, float scale, float size) {
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        HudStyle.panel(ctx, 0, 0, WIDTH, HEIGHT, alpha);
        for (int i = 0; i < items.length; i++) {
            ItemStack item = items[i];
            if (item.isEmpty()) continue;
            float step = (WIDTH - 7) / items.length;
            float cx = 3.5f + (i + .5f) * step;
            pose.pushMatrix();
            pose.translate(cx - size / 2, 11 - size / 2);
            pose.scale(size / 16, size / 16);
            ctx.item(item, 0, 0);
            pose.popMatrix();
            int max = item.getMaxDamage();
            if (!item.isDamageableItem() || max <= 0) continue;
            float fraction = Math.clamp((max - item.getDamageValue()) / (float)max, 0f, 1f);
            float width = Math.min(20f, step - 3f);
            float left = cx - width * .5f;
            RenderUtils.rounded(ctx, left, 23, width, 2, 1, HudStyle.a(0x60000000, alpha));
            if (fraction > 0) {
                float fill = Math.max(1f, width * fraction);
                RenderUtils.rounded(ctx, left, 23, fill, 2, Math.min(1f, fill / 2),
                        HudStyle.a(0xff000000 | item.getBarColor(), alpha));
            }
        }
        pose.popMatrix();
    }
}
