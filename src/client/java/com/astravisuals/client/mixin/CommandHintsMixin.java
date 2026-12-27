package com.astravisuals.client.mixin;

import com.astravisuals.client.command.GhostCommands;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;

/** Completes ",ghostvisuals ..." in the chat the way the game completes its own commands. */
@Mixin(CommandSuggestions.class)
abstract class CommandHintsMixin {
    @Shadow @Final private EditBox input;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow private boolean allowSuggestions;
    @Shadow private boolean keepSuggestions;

    @Shadow public abstract void showSuggestions(boolean narrated);

    @Inject(method = "updateCommandInfo", at = @At("RETURN"))
    private void ghost$hints(CallbackInfo ci) {
        String text = input.getValue();
        if (keepSuggestions || !text.startsWith(",g") || input.getCursorPosition() != text.length()) return;
        GhostCommands.Hints hints = GhostCommands.hints(text);
        if (hints == null) return;
        SuggestionsBuilder builder = new SuggestionsBuilder(text, hints.from());
        for (String word : hints.words()) builder.suggest(word);
        pendingSuggestions = CompletableFuture.completedFuture(builder.build());
        if (allowSuggestions) showSuggestions(false);
    }
}
