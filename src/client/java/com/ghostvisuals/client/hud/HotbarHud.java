package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The nine item slots on a glass panel; hearts, food and experience follow it (see HotbarMixin). */
final class HotbarHud extends HudElement {
    private static final int SLOT = 20, WIDTH = 182, HEIGHT = 22;

    /** Raises the stack counts so they stay clear of the white bar under the selected slot. */
    private static final int COUNT_LIFT = 2;

    private final com.ghostvisuals.client.module.setting.ModeSetting style = option(HudStyle.tileSetting());
    private float selected = -1f;

    HotbarHud(BooleanSetting visible) {
        super("hotbar", "Hotbar", visible, H.CENTER, V.BOTTOM, 0, 0, null);
    }

    @Override public boolean replacesGame() {
        return true;
    }

    /** Same rounding as the game, so the slots do not land half a pixel aside on odd widths. */
    @Override public float anchorX(int sw) {
        return ha == H.CENTER && ox == 0f ? sw / 2 - WIDTH / 2f * drawScale() : super.anchorX(sw);
    }

    private static Player player(Minecraft mc) {
        return mc.getCameraEntity() instanceof Player p ? p : null;
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        w = h = 0;
        if (player(mc) == null || (!editor && mc.player.isSpectator())) return;
        w = WIDTH;
        h = HEIGHT;
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        Minecraft mc = Minecraft.getInstance();
        Player player = player(mc);
        if (player == null) return;
        int slot = player.getInventory().getSelectedSlot();
        // the highlight glides between slots instead of jumping
        if (selected < 0f) selected = slot;
        selected += (slot - selected) * (1f - (float) Math.exp(-28f * dt));

        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        boolean tiles = style.getIndex() == 1;
        // the slots keep their places, so the hearts above still line up
        float inset = tiles ? HudStyle.TILE_GAP / 2f : 0f;
        if (tiles) for (int i = 0; i < 9; i++) HudStyle.tile(ctx, 1f + i * SLOT + inset, 1f, SLOT - inset * 2f, SLOT, alpha);
        else HudStyle.panel(ctx, 0, 0, WIDTH, HEIGHT, alpha);
        float sx = 1f + selected * SLOT;
        RenderUtils.rounded(ctx, sx + inset, 1f, SLOT - inset * 2f, SLOT, tiles ? 5f : 6f, HudStyle.a(0x52FFFFFF, alpha));
        RenderUtils.rounded(ctx, sx + 6f, 19f, SLOT - 12f, 1.5f, .75f, HudStyle.a(0xF0FFFFFF, alpha));

        ItemStack off = player.getOffhandItem();
        boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
        if (!off.isEmpty()) {
            int left = rightHanded ? -HEIGHT - 5 : WIDTH + 5;
            if (tiles) HudStyle.tile(ctx, left + 1f + inset, 1f, SLOT - inset * 2f, SLOT, alpha);
            else HudStyle.panel(ctx, left, 0, HEIGHT, HEIGHT, alpha);
            item(ctx, mc, player, off, left + 3, 3, 10, COUNT_LIFT);
        }
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty()) {
                // an empty slot shows its key number
                RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Integer.toString(i + 1), 1f + i * SLOT + SLOT / 2f,
                        HEIGHT / 2f, HudStyle.a(0x8CFFFFFF, alpha), 8.5f / 11f);
            } else {
                item(ctx, mc, player, stack, 3 + i * SLOT, 3, i + 1, COUNT_LIFT);
            }
        }
        attackCharge(ctx, mc, rightHanded ? WIDTH + 4 : -8, alpha);
        pose.popMatrix();
    }

    /** Same pop when an item is picked up, durability bar and count in the game's own font. */
    static void item(GuiGraphicsExtractor ctx, Minecraft mc, Player player, ItemStack stack, int x, int y, int seed, int lift) {
        if (stack.isEmpty()) return;
        float pop = stack.getPopTime() - mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var pose = ctx.pose();
        if (pop > 0f) {
            float s = 1f + pop / 5f;
            pose.pushMatrix();
            pose.translate(x + 8, y + 12);
            pose.scale(1f / s, (s + 1f) / 2f);
            pose.translate(-(x + 8), -(y + 12));
        }
        ctx.item(player, stack, x, y, seed);
        if (pop > 0f) pose.popMatrix();
        // durability and cooldown are drawn by the game; the count is placed here so it can be lifted
        ctx.itemDecorations(mc.font, stack, x, y, "");
        if (stack.getCount() > 1) {
            String count = Integer.toString(stack.getCount());
            // this version draws by depth, and the cooldown shade would cover the count
            //#if 1.21.4
            //$ com.ghostvisuals.compat.Gui2d.stack(ctx).pushPose();
            //$ com.ghostvisuals.compat.Gui2d.stack(ctx).translate(0f, 0f, 300f);
            //#endif
            ctx.text(mc.font, count, x + 17 - mc.font.width(count), y + 9 - lift, 0xFFFFFFFF, true);
            //#if 1.21.4
            //$ com.ghostvisuals.compat.Gui2d.stack(ctx).popPose();
            //#endif
        }
    }

    /** Only for players who put the game's attack indicator on the hotbar. */
    private static void attackCharge(GuiGraphicsExtractor ctx, Minecraft mc, float x, float alpha) {
        if (mc.options.attackIndicator().get() != AttackIndicatorStatus.HOTBAR) return;
        float charge = mc.player.getAttackStrengthScale(0f);
        if (charge >= 1f) return;
        RenderUtils.rounded(ctx, x, 2f, 4f, HEIGHT - 4f, 2f, HudStyle.a(0x70000000, alpha));
        float fill = Math.max(2f, (HEIGHT - 4f) * charge);
        RenderUtils.rounded(ctx, x, HEIGHT - 2f - fill, 4f, fill, Math.min(2f, fill / 2f), HudStyle.a(0xF0FFFFFF, alpha));
    }
}
