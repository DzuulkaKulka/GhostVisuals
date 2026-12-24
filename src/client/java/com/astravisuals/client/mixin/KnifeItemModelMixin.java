package com.astravisuals.client.mixin;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.astravisuals.client.knife.ButterflyModule;

@Mixin(ItemModelResolver.class)
abstract class KnifeItemModelMixin {
	@ModifyVariable(method = "appendItemLayers", at = @At("HEAD"), argsOnly = true)
	private ItemStack butterfly$swordAsKnife(ItemStack stack, ItemStackRenderState state, ItemStack sameStack, ItemDisplayContext context, Level level,
		ItemOwner owner, int seed) {
		ItemStack knife = com.astravisuals.client.karambit.SzponModule.modelStack(ButterflyModule.modelStack(stack, owner), owner);
		return com.astravisuals.client.m9.M9Module.modelStack(knife, owner);
	}
}
