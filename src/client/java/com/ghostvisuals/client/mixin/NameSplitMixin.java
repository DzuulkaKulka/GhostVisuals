package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.NameChanger;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A nick of another length must not shift line breaks: whole messages are renamed before they are
 * split, and the methods that return positions in your own string see it unchanged.
 */
@Mixin(StringSplitter.class)
public class NameSplitMixin {

    @ModifyVariable(method = {
            "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Ljava/util/function/BiConsumer;)V",
            "headByWidth"}, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private FormattedText ghostvisuals$rename(FormattedText text) {
        return NameChanger.apply(text);
    }

    @WrapMethod(method = "splitLines(Ljava/lang/String;ILnet/minecraft/network/chat/Style;ZLnet/minecraft/client/StringSplitter$LinePosConsumer;)V")
    private void ghostvisuals$rawLines(String text, int width, Style style, boolean all,
                                       StringSplitter.LinePosConsumer out, Operation<Void> original) {
        NameChanger.beginRaw();
        try {
            original.call(text, width, style, all, out);
        } finally {
            NameChanger.endRaw();
        }
    }

    @WrapMethod(method = "findLineBreak")
    private int ghostvisuals$rawBreak(String text, int width, Style style, Operation<Integer> original) {
        NameChanger.beginRaw();
        try {
            return original.call(text, width, style);
        } finally {
            NameChanger.endRaw();
        }
    }
}
