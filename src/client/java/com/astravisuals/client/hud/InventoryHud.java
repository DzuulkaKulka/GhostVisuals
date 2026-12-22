package com.astravisuals.client.hud;

import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/** The three rows of the backpack (without the hotbar) on a glass panel. */
final class InventoryHud extends HudElement {
    private static final int SLOT = 18, PAD = 4;

    InventoryHud(BooleanSetting visible) {
        super("inventory", "Inventory", visible, H.LEFT, V.CENTER, 6, -10, null);
    }

    private static Player player(Minecraft mc) {
        return mc.getCameraEntity() instanceof Player p ? p : null;
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        w = h = 0;
        if (player(mc) == null || (!editor && mc.player.isSpectator())) return;
        w = 9 * SLOT + PAD * 2;
        h = 3 * SLOT + PAD * 2;
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        Minecraft mc = Minecraft.getInstance();
        Player player = player(mc);
        if (player == null) return;
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        HudStyle.panel(ctx, 0, 0, w, h, alpha);
        for (int i = 0; i < 27; i++) {
            int sx = PAD + i % 9 * SLOT, sy = PAD + i / 9 * SLOT;
            RenderUtils.rounded(ctx, sx + .5f, sy + .5f, SLOT - 1f, SLOT - 1f, 4f, HudStyle.a(0x16FFFFFF, alpha));
            HotbarHud.item(ctx, mc, player, player.getInventory().getItem(9 + i), sx + 1, sy + 1, i + 10, 0);
        }
        pose.popMatrix();
    }
}
