package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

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

    /** Whether this arm is drawn on its own. An arm that holds a map only moves along with the map. */
    private static boolean bareHand;

    private static NumberSetting[] of(HumanoidArm arm) {
        return arm == HumanoidArm.LEFT ? instance.left : instance.right;
    }

    /**
     * Outermost step, before the swing and the vanilla hand position. The swing is applied inside of it,
     * so it always plays around the item, wherever that was moved to.
     */
    public static void place(PoseStack pose, HumanoidArm arm, ItemStack stack, InteractionHand hand, boolean otherHandEmpty) {
        bareHand = stack.isEmpty();
        if (!active()) return;
        // a map held in both hands belongs to neither of them
        if (hand == InteractionHand.MAIN_HAND && otherHandEmpty && stack.has(DataComponents.MAP_ID)) return;
        NumberSetting[] s = of(arm);
        pose.translate(s[0].get(), s[1].get(), s[2].get());
    }

    /**
     * Innermost step, right before the item is drawn: turns and scales it around the grip.
     * Swings and use poses come before it and keep their direction on screen however the item is turned.
     */
    public static void turn(PoseStack pose, HumanoidArm arm) {
        if (!active()) return;
        NumberSetting[] s = of(arm);
        if (s[3].get() != 0f) pose.mulPose(Axis.XP.rotationDegrees(s[3].get()));
        if (s[4].get() != 0f) pose.mulPose(Axis.YP.rotationDegrees(s[4].get()));
        if (s[5].get() != 0f) pose.mulPose(Axis.ZP.rotationDegrees(s[5].get()));
        float k = s[6].get();
        if (k != 1f) pose.scale(k, k, k);
    }

    /** The same for the bare hand, around the fist. Vanilla has turned the view by 45 degrees at this point. */
    public static void turnBareHand(PoseStack pose, HumanoidArm arm) {
        if (!active() || !bareHand) return;
        float side = arm == HumanoidArm.LEFT ? -1f : 1f;
        pose.translate(.363f * side, .121f, -.229f);
        pose.mulPose(Axis.YP.rotationDegrees(-45f * side));
        turn(pose, arm);
        pose.mulPose(Axis.YP.rotationDegrees(45f * side));
        pose.translate(-.363f * side, -.121f, .229f);
    }

    /** For models that find their own place in view space, such as the knives: both steps at once. */
    public static void whole(PoseStack pose, HumanoidArm arm) {
        if (!active()) return;
        NumberSetting[] s = of(arm);
        float side = arm == HumanoidArm.LEFT ? -1f : 1f;
        pose.translate(s[0].get() + .56f * side, s[1].get() - .52f, s[2].get() - .72f);
        turn(pose, arm);
        pose.translate(-.56f * side, .52f, .72f);
    }
}
