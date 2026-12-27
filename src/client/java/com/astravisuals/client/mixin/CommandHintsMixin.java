package com.astravisuals.client.mixin;

import com.astravisuals.client.command.GhostCommands;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** Completes ",ghostvisuals ..." in the chat the way the game completes its own commands. */
@Mixin(CommandSuggestions.class)
abstract class CommandHintsMixin {
    @Shadow @Final private EditBox input;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow private boolean allowSuggestions;
    @Shadow private boolean keepSuggestions;

    @Shadow public abstract void showSuggestions(boolean narrated);

    /** How many words the open list has, 0 without one. */
    @Unique private int ghost$words;

    @Inject(method = "updateCommandInfo", at = @At("RETURN"))
    private void ghost$hints(CallbackInfo ci) {
        if (keepSuggestions) return;
        ghost$words = 0;
        String text = input.getValue();
        if (!text.startsWith(",") || input.getCursorPosition() != text.length()) return;
        GhostCommands.Hints hints = GhostCommands.hints(text);
        if (hints == null) return;
        SuggestionsBuilder builder = new SuggestionsBuilder(text, hints.from());
        for (String word : hints.words()) {
            if (word.matches("0|[1-9]\\d{0,2}")) builder.suggest(Integer.parseInt(word));
            else builder.suggest(word);
        }
        ghost$words = hints.words().size();
        pendingSuggestions = CompletableFuture.completedFuture(builder.build());
        if (allowSuggestions) showSuggestions(false);
    }

    /** Tab on a finished word goes on to the next one. With several words to pick from, Tab still walks through them. */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
//#if 26.2 1.21.11
    private void ghost$next(net.minecraft.client.input.KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        int key = event.key();
//#else
//$     private void ghost$next(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> cir) {
//#endif
        String text = input.getValue();
        if (key != GLFW.GLFW_KEY_TAB || ghost$words > 1 || !text.startsWith(",") || input.getCursorPosition() != text.length()
                || !GhostCommands.wantsMore(text)) return;
        keepSuggestions = false;
        input.setValue(text + " ");
        cir.setReturnValue(true);
    }
}
