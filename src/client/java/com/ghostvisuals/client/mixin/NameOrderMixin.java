package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.NameChanger;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.SubStringSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Text is taken apart here before it is drawn: the last place where a name in several colours is still together. */
@Mixin(SubStringSource.class)
public class NameOrderMixin {

    @ModifyVariable(method = "create(Lnet/minecraft/network/chat/FormattedText;Lit/unimi/dsi/fastutil/ints/Int2IntFunction;Ljava/util/function/UnaryOperator;)Lnet/minecraft/network/chat/SubStringSource;",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static FormattedText ghostvisuals$rename(FormattedText text) {
        return NameChanger.apply(text);
    }
}
