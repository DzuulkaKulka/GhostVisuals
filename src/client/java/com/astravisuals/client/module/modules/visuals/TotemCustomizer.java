package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.ActionSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Size of the totem that flies across the screen and loudness of its sound. */
public final class TotemCustomizer extends Module {
    private static TotemCustomizer instance;
    private final NumberSetting size = add(new NumberSetting("Size on screen", 60f, 0f, 150f, 5f, "%").asPercent());
    private final NumberSetting volume = add(new NumberSetting("Sound volume", 50f, 0f, 100f, 5f, "%"));

    public TotemCustomizer() {
        super("TotemCustomizer", "Smaller totem on screen and quieter totem sound", Category.VISUALS);
        instance = this;
        add(new ActionSetting("Preview", "Show totem", TotemCustomizer::preview));
    }

    private static void preview() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        mc.gameRenderer.displayItemActivation(new ItemStack(Items.TOTEM_OF_UNDYING));
        mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.TOTEM_USE,
                SoundSource.PLAYERS, 1f, 1f, false);
    }

    public static float scale(ItemStack item) {
        if (instance == null || !instance.isEnabled() || !item.is(Items.TOTEM_OF_UNDYING)) return 1f;
        return instance.size.get() / 100f;
    }

    public static float volume(SoundInstance sound, float original) {
        if (instance == null || !instance.isEnabled() || !sound.getIdentifier().getPath().equals("item.totem.use")) {
            return original;
        }
        return original * instance.volume.get() / 100f;
    }
}
