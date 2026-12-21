package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.gui.WardrobeScreen;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.ActionSetting;
import net.minecraft.client.Minecraft;

/** Another skin and cape on your own screen only; chosen in {@link WardrobeScreen}. */
public class SkinChanger extends Module {
    public SkinChanger() {
        super("SkinChanger", "Custom skin and cape, only you see them", Category.VISUALS);
        add(new ActionSetting("Wardrobe", "Open", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreenAndShow(new WardrobeScreen(mc.gui.screen()));
        }));
    }
}
