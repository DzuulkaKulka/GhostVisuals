package com.astravisuals.client.knife;

import com.astravisuals.client.mixin.SpecialModelRenderersAccessor;
import com.astravisuals.client.module.modules.visuals.ButterflyKnife;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/** Hooks of the Butterfly Knife module: loading, ticking, its two keys and the clicks. Visual only. */
public final class Knife {
    private Knife() {}

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("butterfly", path);
    }

    public static void init() {
        KnifeModel.load();
        SpecialModelRenderersAccessor.butterfly$idMapper().put(id("knife"), KnifeSpecialRenderer.Unbaked.MAP_CODEC);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) KnifeAnimator.tick();
            ButterflyKnife.pollKeys(client);
        });
        // clickCount is 0 while the button is only held (mining); the sword always attacks as usual
        ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> {
            if (clickCount != 0 && ButterflyModule.looksLikeKnife(player.getMainHandItem())) KnifeAnimator.attackLight();
            return false;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide() && hand == InteractionHand.MAIN_HAND && ButterflyModule.looksLikeKnife(stack)
                    && !player.isSpectator() && !player.getCooldowns().isOnCooldown(stack) && !KnifeAnimator.stabbing()) {
                KnifeAnimator.attackHeavy();
            }
            return InteractionResult.PASS;
        });
    }
}
