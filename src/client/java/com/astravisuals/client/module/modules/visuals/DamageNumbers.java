package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.modules.player.FakePlayer;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fortnite-style numbers next to whoever you hit. The amount is the health the server reports as lost,
 * so it is the real damage (servers that hide health show nothing).
 */
public final class DamageNumbers extends Module {
    private static DamageNumbers instance;
    private final NumberSetting size = add(new NumberSetting("Size", 1.6f, 1f, 3f, 0.1f, "x").asPercent());
    private final ModeSetting unit = add(new ModeSetting("Show as", new String[]{"Health points", "Hearts"}, 0));

    private static final class Watch {
        LivingEntity target;
        float health;
        long until;
        boolean crit;
    }

    private record Number(Vec3 at, String text, boolean crit, long born, float side) {}

    private final Map<Integer, Watch> watched = new HashMap<>();
    private final List<Number> numbers = new ArrayList<>();
    private int counter;

    public DamageNumbers() {
        super("DamageNumbers", "Damage you deal pops up next to the target", Category.VISUALS);
        instance = this;
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (isEnabled() && level.isClientSide() && player == Minecraft.getInstance().player
                    && entity instanceof LivingEntity living && !FakePlayer.isDummy(entity)) {
                watch(living);
            }
            return InteractionResult.PASS;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("astravisuals", "damage_numbers"), this::render);
    }

    private static float total(LivingEntity e) {
        return e.getHealth() + e.getAbsorptionAmount();
    }

    private void watch(LivingEntity target) {
        LocalPlayer p = Minecraft.getInstance().player;
        boolean crit = p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround()
                && !p.onClimbable() && !p.isInWater() && !p.isSprinting() && !p.isPassenger();
        Watch watch = watched.computeIfAbsent(target.getId(), id -> {
            Watch w = new Watch();
            w.health = total(target);
            return w;
        });
        watch.target = target;
        watch.crit = crit;
        watch.until = System.currentTimeMillis() + 1200;
    }

    /** For damage that is already known, such as on the fake player. */
    public static void show(LivingEntity target, float amount, boolean crit) {
        if (instance != null && instance.isEnabled()) instance.pop(target, amount, crit);
    }

    private void pop(LivingEntity target, float amount, boolean crit) {
        if (amount < 0.05f) return;
        float shown = unit.getIndex() == 1 ? amount / 2f : amount;
        String text = String.valueOf(Math.round(shown * 10) / 10f);
        if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
        float side = (counter++ % 2 == 0 ? 1f : -1f) * (0.45f + 0.15f * (counter % 3));
        numbers.add(new Number(target.position().add(0, target.getBbHeight() * 0.8, 0), text, crit,
                System.currentTimeMillis(), side));
        if (numbers.size() > 30) numbers.removeFirst();
    }

    @Override
    public void onTick() {
        long now = System.currentTimeMillis();
        watched.values().removeIf(watch -> {
            float health = total(watch.target);
            if (health < watch.health && mine(watch.target)) pop(watch.target, watch.health - health, watch.crit);
            watch.health = health;
            return now > watch.until || watch.target.isRemoved();
        });
    }

    /** The server says what hurt someone; without that information the loss right after your hit counts as yours. */
    private static boolean mine(LivingEntity target) {
        var source = target.getLastDamageSource();
        if (source == null) return true;
        if (source.getEntity() != null) return source.getEntity() == Minecraft.getInstance().player;
        return !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_FALL)
                && !source.is(DamageTypeTags.IS_DROWNING) && !source.is(DamageTypeTags.IS_FREEZING);
    }

    @Override
    protected void onDisable() {
        watched.clear();
        numbers.clear();
    }

    private void render(GuiGraphicsExtractor ctx, DeltaTracker delta) {
        if (!isEnabled() || numbers.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.gui.hud.isHidden()) return;
        long now = System.currentTimeMillis();
        numbers.removeIf(n -> now - n.born > 1100);
        var camera = mc.gameRenderer.mainCamera();
        int width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight();
        for (Number n : numbers) {
            Vec3 offset = n.at.subtract(camera.position());
            if (camera.forwardVector().dot(offset.toVector3f()) <= 0.1f) continue;
            var point = mc.gameRenderer.projectPointToScreen(n.at);
            float t = (now - n.born) / 1100f;
            // jumps out to the side, pops bigger, then floats up and fades
            float out = 1f - (1f - Math.min(1f, t * 3f)) * (1f - Math.min(1f, t * 3f));
            float x = (float) (1 + point.x) * width / 2f + n.side * 42f * out;
            float y = (float) (1 - point.y) * height / 2f - 30f * t;
            float pop = t < 0.14f ? 0.6f + t / 0.14f * 0.9f : 1.5f - Math.min(1f, (t - 0.14f) * 5f) * 0.5f;
            float scale = size.get() * pop * (n.crit ? 1.25f : 1f);
            int alpha = (int) (255 * Math.max(0, Math.min(1, (1f - t) * 3f)));
            if (alpha < 8) continue;
            var text = Component.literal(n.text).withStyle(style -> style.withBold(true));
            var font = mc.font;
            ctx.pose().pushMatrix();
            ctx.pose().translate(x, y);
            ctx.pose().scale(scale, scale);
            int left = -font.width(text) / 2;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx != 0 || dy != 0) ctx.text(font, text, left + dx, -4 + dy, alpha << 24 | 0x101018, false);
                }
            }
            ctx.text(font, text, left, -4, alpha << 24 | (n.crit ? 0xFFD21E : 0xFFFFFF), false);
            ctx.pose().popMatrix();
        }
    }
}
