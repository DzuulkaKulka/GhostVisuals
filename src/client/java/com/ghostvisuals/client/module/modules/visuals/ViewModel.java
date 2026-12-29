package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.HiddenSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/** Moves, turns and scales the first-person hand and held item, separately for each hand. */
public final class ViewModel extends Module {
    private static ViewModel instance;

    /** Position, rotation and scale of the right hand. The left hand gets the mirror image. */
    private record Preset(String name, float... values) {
        float at(HumanoidArm arm, int i) {
            return arm == HumanoidArm.LEFT && (i == 0 || i == 4 || i == 5) ? -values[i] : values[i];
        }
    }

    private static final Preset[] PRESETS = {
            new Preset("Default", 0f, 0f, 0f, 0f, 0f, 0f, 1f),
            new Preset("Low", 0f, -.14f, 0f, 0f, 0f, 0f, 1f),
            new Preset("Small", 0f, .06f, 0f, 0f, 0f, 0f, .6f),
            new Preset("Big", -.1f, 0f, 0f, 0f, 0f, 0f, 1.25f),
            new Preset("Far", 0f, 0f, -.5f, 0f, 0f, 0f, 1f),
            new Preset("Centered", -.35f, -.05f, 0f, 0f, 0f, 0f, 1f),
            new Preset("Tilted", 0f, .1f, -.1f, 0f, 0f, 40f, 1f),
            new Preset("Sideways", 0f, .1f, 0f, 0f, 0f, 60f, 1f),
            new Preset("Forward", 0f, .1f, 0f, -40f, 0f, 0f, 1f),
            new Preset("Side view", 0f, .1f, 0f, 0f, 90f, 0f, 1f),
            new Preset("Upright", -.1f, .05f, 0f, 0f, -45f, 0f, 1f),
            new Preset("Reverse grip", 0f, .3f, 0f, 180f, 0f, 0f, 1f)};
    /** The last choice in the list: whatever was set by hand. */
    private static final int CUSTOM = PRESETS.length;
    /** Only for the main hand when both are set at once: an upside down shield would cover half the screen. */
    private static final int REVERSE = CUSTOM - 1;

    private static int forBoth(HumanoidArm arm, int index) {
        return index == REVERSE && arm != Minecraft.getInstance().options.mainHand().get() ? 0 : index;
    }

    private final ModeSetting preset = add(new PresetSetting());
    private final BooleanSetting gizmo = add(new BooleanSetting("Editor in chat", true));
    private final NumberSetting[] right = hand("Right");
    private final NumberSetting[] left = hand("Left");

    /** What was set by hand before a preset replaced it, right hand first; null when there was nothing. */
    private float[] own;

    {
        add(new HiddenSetting("Own position", this::saveOwn, this::loadOwn));
    }

    /** Has no state of its own: it always tells which preset the sliders match. */
    private static final class PresetSetting extends ModeSetting {
        PresetSetting() {
            super("Preset", names(), 0);
        }

        private static String[] names() {
            String[] names = new String[CUSTOM + 1];
            for (int i = 0; i < CUSTOM; i++) names[i] = PRESETS[i].name;
            names[CUSTOM] = "Custom";
            return names;
        }

        @Override
        public int getIndex() {
            if (instance == null) return 0;
            int right = preset(HumanoidArm.RIGHT), left = preset(HumanoidArm.LEFT);
            for (int i = 0; i < CUSTOM; i++)
                if (right == forBoth(HumanoidArm.RIGHT, i) && left == forBoth(HumanoidArm.LEFT, i)) return i;
            return CUSTOM;
        }

        @Override
        public String get() {
            return optionAt(getIndex());
        }

        @Override
        public void setIndex(int index) {
            if (instance == null) return;
            if (getIndex() == CUSTOM) for (HumanoidArm arm : HumanoidArm.values()) instance.keep(arm);
            for (HumanoidArm arm : HumanoidArm.values()) instance.fill(arm, forBoth(arm, index));
        }
    }

    /** Which preset this hand matches. */
    private static int preset(HumanoidArm arm) {
        NumberSetting[] set = of(arm);
        for (int p = 0; p < CUSTOM; p++) {
            int same = 0;
            while (same < set.length && Math.abs(set[same].get() - PRESETS[p].at(arm, same)) < .001f) same++;
            if (same == set.length) return p;
        }
        return CUSTOM;
    }

    public static String presetName(HumanoidArm arm, boolean both) {
        return both ? instance.preset.get() : instance.preset.optionAt(preset(arm));
    }

    /** One preset further or back, for one hand or for both. */
    public static void nextPreset(HumanoidArm arm, boolean both, int direction) {
        int count = instance.own == null ? CUSTOM : CUSTOM + 1;
        int now = both ? instance.preset.getIndex() : preset(arm);
        // from an own position without a place in the list yet: forward to the first one, back to the last one
        int next = now >= count || now == CUSTOM ? (direction > 0 ? 0 : CUSTOM - 1) : Math.floorMod(now + direction, count);
        if (both) instance.preset.setIndex(next);
        else {
            if (now == CUSTOM) instance.keep(arm);
            instance.fill(arm, next);
        }
    }

    private void keep(HumanoidArm arm) {
        if (own == null) {
            own = new float[14];
            own[6] = own[13] = 1f;
        }
        NumberSetting[] set = of(arm);
        for (int i = 0; i < 7; i++) own[(arm == HumanoidArm.LEFT ? 7 : 0) + i] = set[i].get();
    }

    private void fill(HumanoidArm arm, int index) {
        if (index >= CUSTOM && own == null) return;
        NumberSetting[] set = of(arm);
        for (int i = 0; i < 7; i++)
            set[i].set(index < CUSTOM ? PRESETS[index].at(arm, i) : own[(arm == HumanoidArm.LEFT ? 7 : 0) + i]);
    }

    private String saveOwn() {
        if (own == null) return "";
        StringBuilder text = new StringBuilder();
        for (float v : own) text.append(text.isEmpty() ? "" : " ").append(v);
        return text.toString();
    }

    private void loadOwn(String text) {
        own = null;
        String[] parts = text.trim().split(" ");
        if (parts.length != 14) return;
        float[] read = new float[14];
        for (int i = 0; i < 14; i++) {
            try {
                read[i] = Float.parseFloat(parts[i]);
            } catch (NumberFormatException e) {
                return;
            }
        }
        own = read;
    }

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
        if (preset(arm) == CUSTOM) instance.keep(arm);
        instance.fill(arm, 0);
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
