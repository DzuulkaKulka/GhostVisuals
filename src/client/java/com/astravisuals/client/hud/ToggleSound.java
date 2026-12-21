package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Short UI sound when a module is switched on (higher) or off (lower). */
public final class ToggleSound {

    private ToggleSound() {}

    public static void play(boolean enabled) {
        if (!Theme.toggleSounds() || Notifications.isSuppressed()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        float pitch = enabled ? 1.65f : 1.05f;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 0.4f));
    }
}
