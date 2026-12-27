package com.ghostvisuals.client.knife;

import com.ghostvisuals.client.karambit.Karambit;
import com.ghostvisuals.client.karambit.SzponModule;
import com.ghostvisuals.client.m9.M9;
import com.ghostvisuals.client.m9.M9Module;
import com.ghostvisuals.client.mixin.SpecialModelRenderersAccessor;
import com.ghostvisuals.client.module.modules.visuals.KnifeModule;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/** Hooks of the knife module: loading, ticking, its keys and the clicks. Visual only. */
public final class Knife {
    private Knife() {}

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("butterfly", path);
    }

    public static void init() {
        KnifeModel.load();
        SpecialModelRenderersAccessor.butterfly$idMapper().put(id("knife"), KnifeSpecialRenderer.Unbaked.MAP_CODEC);
        Karambit.load();
        M9.load();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) {
                KnifeAnimator.tick();
                Karambit.tick();
                M9.tick();
            }
            KnifeModule.pollKeys(client);
        });
        // clickCount is 0 while the button is only held (mining); the sword always attacks as usual
        ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> {
            if (clickCount != 0) {
                ItemStack stack = player.getMainHandItem();
                if (ButterflyModule.looksLikeKnife(stack)) KnifeAnimator.attackLight();
                if (SzponModule.looksLikeKnife(stack)) Karambit.attackLight();
                if (M9Module.looksLikeKnife(stack)) M9.attackLight();
            }
            return false;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide() && hand == InteractionHand.MAIN_HAND && !player.isSpectator() && !player.getCooldowns().isOnCooldown(stack)) {
                if (ButterflyModule.looksLikeKnife(stack) && !KnifeAnimator.stabbing()) KnifeAnimator.attackHeavy();
                // the karambit has no second attack: the right button does nothing with it
                if (M9Module.looksLikeKnife(stack)) M9.attackHeavy();
            }
            return InteractionResult.PASS;
        });
    }
}
