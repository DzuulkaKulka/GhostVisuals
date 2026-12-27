package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.gui.WardrobeScreen;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ActionSetting;
import net.minecraft.client.Minecraft;

/** Another skin and cape on your own screen only; chosen in {@link WardrobeScreen}. */
public class SkinChanger extends Module {
    public SkinChanger() {
        super("SkinChanger", "Custom skin and cape, only you see them", Category.VISUALS);
        add(new ActionSetting("Wardrobe", "Open", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new WardrobeScreen(mc.gui.screen()));
        }));
    }
}
