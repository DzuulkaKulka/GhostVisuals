package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.NameChanger;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every string the game draws or measures passes through here. */
@Mixin(StringDecomposer.class)
public class NameTextMixin {

    @ModifyVariable(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static String ghostvisuals$rename(String text) {
        return NameChanger.apply(text);
    }

    @ModifyVariable(method = "iterateFormatted(Lnet/minecraft/network/chat/FormattedText;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static FormattedText ghostvisuals$renameParts(FormattedText text) {
        return NameChanger.apply(text);
    }
}
