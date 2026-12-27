package com.astravisuals.client.mixin;

import com.astravisuals.client.module.SmartChat;
//#if 26.2
import net.minecraft.client.multiplayer.chat.GuiMessage;
//#else
//$ import net.minecraft.client.GuiMessage;
//#endif
import net.minecraft.client.gui.components.ChatComponent;
import java.util.List;
import java.util.Objects;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatComponent.class)
abstract class SmartChatMixin {
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;
    @Unique private GuiMessage ghost$last;
    @Unique private GuiMessage.Line ghost$head;
    @Unique private int ghost$count;

    // Change the display copy only. Vanilla retains every original for history and reporting.
    @ModifyVariable(method = "addMessageToDisplayQueue", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private GuiMessage ghost$format(GuiMessage message) {
        SmartChat chat = SmartChat.active();
        GuiMessage old = ghost$last;
        ghost$last = null;
        if (chat == null) return message;
        boolean repeat = chat.group() && old != null && !trimmedMessages.isEmpty()
                && trimmedMessages.get(0) == ghost$head && chatScrollbarPos == 0
                && message.addedTime() >= old.addedTime() && message.addedTime() - old.addedTime() <= 200
                && Objects.equals(message.tag(), old.tag())
                //#if 26.2
                && Objects.equals(message.source(), old.source())
                //#endif
                && message.content().equals(old.content()) && !message.content().getString().isBlank();
        ghost$count = repeat ? ghost$count + 1 : 1;
        var display = chat.decorate(message.content(), ghost$count);
        if (repeat) {
            int n = 1;
            while (n < trimmedMessages.size() && !trimmedMessages.get(n).endOfEntry()) n++;
            trimmedMessages.subList(0, n).clear();
        }
        ghost$last = message;
        return new GuiMessage(message.addedTime(), display, message.signature(),
                //#if 26.2
                message.source(),
                //#endif
                message.tag());
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "addMessageToDisplayQueue", at = @At("RETURN"))
    private void ghost$remember(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ghost$head = trimmedMessages.isEmpty() ? null : trimmedMessages.get(0);
    }
}
