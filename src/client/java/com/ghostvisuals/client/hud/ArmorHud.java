package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

final class ArmorHud extends HudElement {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final ItemStack[] worn = new ItemStack[4];
    // Created lazily: item components are not bound yet when the HUD is constructed at startup.
    private ItemStack[] preview;
    private final ModeSetting style = option(HudStyle.tileSetting());
    private final BooleanSetting enchants = option(new BooleanSetting("Enchants", false));
    private final ModeSetting labels = option(new ModeSetting("Enchant labels", EnchantTags.LABELS, 0)).showWhen(enchants::get);
    private final NumberSetting perItem = option(new NumberSetting("Enchants per item", 4f, 1f, 7f, 1f, "")).showWhen(enchants::get);
    private EnchantTags.Look look;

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
            if (!editor) return;
            if (preview == null) preview = new ItemStack[]{example(Items.DIAMOND_HELMET), example(Items.DIAMOND_CHESTPLATE),
                    example(Items.DIAMOND_LEGGINGS), example(Items.DIAMOND_BOOTS)};
            System.arraycopy(preview, 0, worn, 0, 4);
        }
        look = enchants.get() ? new EnchantTags.Look(labels.getIndex() == 2, Math.round(perItem.get())) : null;
        w = width(worn, style.getIndex() == 1);
        h = height(worn, look);
    }

    private static ItemStack example(net.minecraft.world.item.Item item) {
        return EnchantTags.example(new ItemStack(item), 4, Enchantments.PROTECTION, Enchantments.UNBREAKING, Enchantments.MENDING);
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        strip(ctx, worn, x, y, alpha, 1f, 16f, style.getIndex() == 1, item -> look);
    }

    static boolean damaged(ItemStack item) {
        return !item.isEmpty() && item.isDamageableItem() && item.getMaxDamage() > 0 && item.getDamageValue() > 0;
    }

    private static final float TILE = 20f, GAP = HudStyle.TILE_GAP;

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

    /** With room for the enchantments of the item that has the most of them. */
    static float height(ItemStack[] items, EnchantTags.Look look) {
        return height(items, item -> look);
    }

    static float height(ItemStack[] items, java.util.function.IntFunction<EnchantTags.Look> look) {
        float tags = 0;
        for (int i = 0; i < items.length; i++) tags = Math.max(tags, EnchantTags.height(items[i], look.apply(i)));
        return height(items) + tags;
    }

    static void strip(GuiGraphicsExtractor ctx, ItemStack[] items, float x, float y, float alpha, float scale, float size, boolean tiled,
            java.util.function.IntFunction<EnchantTags.Look> look) {
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        float icons = height(items), rowHeight = height(items, look);
        // the letters stay readable on clear glass over a bright world
        boolean shade = rowHeight > icons && HudStyle.glass();
        if (!tiled) {
            HudStyle.panel(ctx, 0, 0, width(items, false), rowHeight, alpha);
            if (shade) RenderUtils.rounded(ctx, 0, 0, width(items, false), rowHeight, HudStyle.radius(rowHeight), HudStyle.a(0x48000000, alpha));
        }
        float step = 19f;
        int visible = 0;
        for (int i = 0; i < items.length; i++) {
            ItemStack item = items[i];
            if (item.isEmpty()) continue;
            float cx;
            if (tiled) {
                float tileX = visible * (TILE + GAP);
                HudStyle.surface(ctx, tileX, 0, TILE, rowHeight, 5f, HudStyle.PANEL, alpha);
                if (shade) RenderUtils.rounded(ctx, tileX, 0, TILE, rowHeight, 5f, HudStyle.a(0x48000000, alpha));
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
                var font = net.minecraft.client.Minecraft.getInstance().font;
                pose.pushMatrix();
                pose.translate(cx + size / 2 - font.width(count) + 1f, 10f);
                ctx.text(font, count, 0, 0, HudStyle.a(0xffffffff, alpha), true);
                pose.popMatrix();
            }
            if (look.apply(i) != null) EnchantTags.draw(ctx, item, look.apply(i), cx, icons, 17f, alpha);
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
