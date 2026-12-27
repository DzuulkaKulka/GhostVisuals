package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.world.entity.HumanoidArm;

/** Moves, turns and scales the first-person hand and held item, separately for each hand. */
public final class ViewModel extends Module {
    private static ViewModel instance;

    private final BooleanSetting gizmo = add(new BooleanSetting("Editor in chat", true));
    private final NumberSetting[] right = hand("Right");
    private final NumberSetting[] left = hand("Left");

    private NumberSetting[] hand(String side) {
        return new NumberSetting[]{
                add(new NumberSetting(side + " X", 0f, -2f, 2f, 0.01f).asSignedPercent()),
                add(new NumberSetting(side + " Y", 0f, -2f, 2f, 0.01f).asSignedPercent()),
                add(new NumberSetting(side + " Z", 0f, -2f, 2f, 0.01f).asSignedPercent()),
                add(new NumberSetting(side + " Rotate X", 0f, -180f, 180f, 1f, "\u00B0")),
                add(new NumberSetting(side + " Rotate Y", 0f, -180f, 180f, 1f, "\u00B0")),
                add(new NumberSetting(side + " Rotate Z", 0f, -180f, 180f, 1f, "\u00B0")),
                add(new NumberSetting(side + " Scale", 1f, 0.2f, 2f, 0.01f).asPercent(1f))};
    }

    public ViewModel() {
        super("ViewModel", "Moves and turns your hands and held items", Category.VISUALS);
        instance = this;
    }

    public static boolean active() {
        return instance != null && instance.isEnabled();
    }

    /** Whether the drag handles should show over the chat and the HUD editor. */
    public static boolean editorVisible() {
        return active() && instance.gizmo.get();
    }

    /** Index 0..2 position, 3..5 rotation, 6 scale. */
    public static NumberSetting value(HumanoidArm arm, int index) {
        return (arm == HumanoidArm.LEFT ? instance.left : instance.right)[index];
    }

    public static void reset(HumanoidArm arm) {
        NumberSetting[] set = arm == HumanoidArm.LEFT ? instance.left : instance.right;
        for (int i = 0; i < set.length; i++) set[i].set(i == 6 ? 1f : 0f);
    }

    /** Called before the vanilla hand position: moves in view space. */
    public static void translate(PoseStack pose, HumanoidArm arm) {
        if (!active()) return;
        NumberSetting[] s = arm == HumanoidArm.LEFT ? instance.left : instance.right;
        pose.translate(s[0].get(), s[1].get(), s[2].get());
    }

    /** Called after the vanilla hand position: turns and scales around the item itself. */
    public static void rotate(PoseStack pose, HumanoidArm arm) {
        if (!active()) return;
        NumberSetting[] s = arm == HumanoidArm.LEFT ? instance.left : instance.right;
        if (s[3].get() != 0f) pose.mulPose(Axis.XP.rotationDegrees(s[3].get()));
        if (s[4].get() != 0f) pose.mulPose(Axis.YP.rotationDegrees(s[4].get()));
        if (s[5].get() != 0f) pose.mulPose(Axis.ZP.rotationDegrees(s[5].get()));
        float k = s[6].get();
        if (k != 1f) pose.scale(k, k, k);
    }
}
