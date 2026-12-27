package com.ghostvisuals.client.module.modules.player;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Players glide instead of walking: legs, arms and body stay the way they are when standing. Drawing only. */
public class OldWalking extends Module {
    private static OldWalking instance;
    /** True while the game draws your own hand, so only the hand stops bobbing and not the camera. */
    private static boolean drawingHand;

    private final BooleanSetting straight = add(new BooleanSetting("Keep body straight", true));
    private final BooleanSetting hand = add(new BooleanSetting("Still first person hand", true));
    private final BooleanSetting everyone = add(new BooleanSetting("Other players too", false));

    public OldWalking() {
        super("OldWalkingAnimations", "Legs and arms stay still when you walk, as if you were standing", Category.MOVEMENT);
        instance = this;
    }

    public static boolean still(Entity entity) {
        OldWalking m = instance;
        return m != null && m.isEnabled() && entity instanceof Player
                && (m.everyone.get() || entity == Minecraft.getInstance().player);
    }

    public static boolean straight(Entity entity) {
        return still(entity) && instance.straight.get();
    }

    public static void hand(boolean drawing) {
        drawingHand = drawing;
    }

    public static boolean stillHand() {
        return drawingHand && instance != null && instance.isEnabled() && instance.hand.get();
    }
}
