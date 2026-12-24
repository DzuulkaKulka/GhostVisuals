package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Shows the nearest player: health, armor, hand items and enchants. Every part can be switched off in the
 * element's options, and the panel can sit on the enemy's body or at a fixed place on the screen.
 */
final class EnemyHud extends HudElement {
    private static final Msdf.Face FACE = Msdf.Face.MEDIUM;
    private static final EquipmentSlot[] ARMOR = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
    private static final int MAX_ENCHANTS = 4;
    private static EnemyHud instance;

    private final ModeSetting position = option(new ModeSetting("Position", new String[] { "On screen", "On enemy body" }, 0));
    private final ModeSetting bodies = option(new ModeSetting("Body players",
            new String[]{"1","2","3","4","5","6","7","8","9","10","15","20","Infinite"}, 0));
    private final NumberSetting range = option(new NumberSetting("Range", 30f, 5f, 100f, 5f, " m"));
    private final BooleanSetting showName = option(new BooleanSetting("Name", true));
    private final BooleanSetting showDistance = option(new BooleanSetting("Distance", true));
    private final BooleanSetting showHealth = option(new BooleanSetting("Health", true));
    private final BooleanSetting showArmor = option(new BooleanSetting("Armor", true));
    private final BooleanSetting showHeld = option(new BooleanSetting("Held item", true));
    private final BooleanSetting showOffhand = option(new BooleanSetting("Offhand", true));
    private final BooleanSetting showHeldEnch = option(new BooleanSetting("Held enchants", true));
    private final BooleanSetting showArmorEnch = option(new BooleanSetting("Armor enchants", true));

    private static final class Motion {
        float life = Float.NaN, shownHp = -1;
        int hurt;
        long hit, seen;

        void update(float hp, float total, int hurtTime, long now) {
            if (seen == 0 || now - seen > 500_000_000L) {
                shownHp = hp;
                hit = 0;
                hurt = 0;
                life = total;
            }
            if (hurtTime > hurt || (total < life && (hit == 0 || now-hit > 150_000_000L))) hit = now;
            hurt = hurtTime;
            life = total;
            seen = now;
        }
    }
    private final java.util.WeakHashMap<Player,Motion> motions = new java.util.WeakHashMap<>();
    private final Motion previewMotion = new Motion();
    private Motion motion = previewMotion;
    private Player bodyTarget;

    /** The players whose bodies carry a panel, nearest first. */
    private List<Player> bodyTargets(Minecraft mc, int sw, int sh) {
        int limit = bodies.get().equals("Infinite") ? Integer.MAX_VALUE : Integer.parseInt(bodies.get());
        double maxSq = range.get()*range.get();
        List<Player> candidates = new ArrayList<>();
        for (Player player : mc.level.players()) {
            if (player == mc.player || com.astravisuals.client.module.modules.visuals.KillEffects.isBody(player)
                    || player.isSpectator() || !player.isAlive()
                    || player.isInvisibleTo(mc.player) || mc.player.distanceToSqr(player) > maxSq) continue;
            if (EnemyAnchor.project(player,sw,sh,0,0) != null) candidates.add(player);
        }
        candidates.sort(java.util.Comparator.comparingDouble(player -> mc.player.distanceToSqr(player)));
        List<Player> selected = new ArrayList<>();
        for (Player player : candidates) {
            if (!mc.player.hasLineOfSight(player)) continue;
            selected.add(player);
            if (selected.size() == limit) break;
        }
        return selected;
    }

    /** Who the Enemy HUD is showing now; the nearest visible player when the HUD is switched off. */
    static List<Player> targets() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return List.of();
        EnemyHud hud = instance;
        boolean shown = hud != null && hud.isShown() && com.astravisuals.client.module.modules.visuals.Hud.isActive();
        if (shown && hud.followsWorld()) {
            var window = mc.getWindow();
            return hud.bodyTargets(mc, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        }
        Player nearest = EnemyAnchor.nearest(mc, shown ? hud.range.get() : 30);
        return nearest == null ? List.of() : List.of(nearest);
    }

    void forEachBody(int sw, int sh, Runnable render) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        List<Player> selected = bodyTargets(mc, sw, sh);
        // Paint distant panels first so the closest one wins overlaps.
        try {
            for (int i=selected.size()-1; i>=0; --i) {
                bodyTarget = selected.get(i);
                render.run();
            }
            if (selected.isEmpty()) { w = h = 0; target = null; }
        } finally {
            bodyTarget = null;
        }
    }

    private String enchants = "";
    private Player target;
    private String name = "";
    private float dist, hp, max, absorb;
    private float mainHeight;
    private static final float ARMOR_SCALE = .8f;
    private final ItemStack[] gear = new ItemStack[6];
    private final ItemStack[] armor = new ItemStack[4];
    private ItemStack main = ItemStack.EMPTY, off = ItemStack.EMPTY;
    private final List<String> heldEnch = new ArrayList<>();
    private final List<String> armorEnch = new ArrayList<>();


    EnemyHud(BooleanSetting visible) {
        super("enemyhud", "Enemy HUD", visible, H.RIGHT, V.CENTER, 8, 0, null);
        java.util.Arrays.fill(armor, ItemStack.EMPTY);
        instance = this;
    }

    @Override public boolean followsWorld() {
        return position.getIndex() == 1;
    }

    @Override public float[] worldPosition(int sw, int sh) {
        if (target == null || w <= 0f) return null;
        var mc = Minecraft.getInstance();
        var pos = target.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        var camera = mc.gameRenderer.mainCamera();
        var side = camera.forwardVector().cross(0,1,0,new org.joml.Vector3f());
        if (side.lengthSquared() < .00001f) side.set(1,0,0);
        side.normalize().mul(target.getBbWidth()*.5f);
        var center = pos.add(0,target.getBbHeight()*.62,0);
        var l = mc.gameRenderer.projectPointToScreen(center.add(side.x,0,side.z));
        var r = mc.gameRenderer.projectPointToScreen(center.add(-side.x,0,-side.z));
        float span = (float)Math.abs(l.x-r.x)*sw*.48f;
        if (!Float.isFinite(span) || span <= 0) return null;
        runtimeScale = Math.min(1f,span/w);
        return EnemyAnchor.project(target, sw, sh, sw(), sh());
    }

    private void collect(ItemStack s, List<String> out, int limit) {
        if (s.isEmpty()) return;
        Set<String> seen = new LinkedHashSet<>(out);
        for (var e : s.getEnchantments().entrySet()) {
            if (seen.size() >= limit) break;
            String t = Enchantment.getFullname(e.getKey(), e.getIntValue()).getString();
            if (seen.add(t)) out.add(t);
        }
    }

    /** Another enchantment in the list would get the same label, like Unbreaking and Infinity in Polish. */
    private boolean shared(String enchant, String label, int letters) {
        for (var group : List.of(heldEnch, armorEnch)) for (String other : group)
            if (!other.equals(enchant) && abbreviate(other, letters).equals(label)) return true;
        return false;
    }

    /** "Protection IV" is ProIV, "Projectile Protection IV" is PProIV: longer names keep a letter of every other word. */
    private static String abbreviate(String enchant, int letters) {
        String[] parts = enchant.trim().split("\\s+");
        int words = parts.length;
        String level = "";
        if (words > 1 && parts[words - 1].matches("[IVXLC]+|\\d+")) level = parts[--words];
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words - 1; i++) out.appendCodePoint(Character.toUpperCase(parts[i].codePointAt(0)));
        String last = parts[words - 1];
        out.append(Character.toUpperCase(last.charAt(0))).append(last, 1, Math.min(letters, last.length()));
        return out.append(level).toString();
    }

    private void load(Minecraft mc, boolean editor) {
        heldEnch.clear();
        armorEnch.clear();
        target = editor ? null : bodyTarget != null ? bodyTarget : EnemyAnchor.nearest(mc, range.get());
        if (target != null) {
            name = target.getName().getString();
            dist = mc.player.distanceTo(target);
            hp = target.getHealth();
            max = Math.max(1f, target.getMaxHealth());
            absorb = target.getAbsorptionAmount();
            for (int i = 0; i < 4; i++) armor[i] = target.getItemBySlot(ARMOR[i]);
            main = target.getMainHandItem();
            off = target.getOffhandItem();
            if (showHeldEnch.get()) { collect(main, heldEnch, MAX_ENCHANTS); collect(off, heldEnch, MAX_ENCHANTS); }
            if (showArmorEnch.get()) {
                for (ItemStack a : armor) collect(a, armorEnch, MAX_ENCHANTS);
            }
        } else if (editor) {
            name = "Enemy";
            dist = 4.2f;
            hp = 14f;
            max = 20f;
            absorb = 0f;
            armor[0] = new ItemStack(Items.DIAMOND_HELMET);
            armor[1] = new ItemStack(Items.DIAMOND_CHESTPLATE);
            armor[2] = new ItemStack(Items.IRON_LEGGINGS);
            armor[3] = new ItemStack(Items.DIAMOND_BOOTS);
            main = new ItemStack(Items.DIAMOND_SWORD);
            off = new ItemStack(Items.SHIELD);
            if (showHeldEnch.get()) { heldEnch.add("Sharpness V"); heldEnch.add("Fire Aspect II"); }
            if (showArmorEnch.get()) armorEnch.add("Protection IV");
        }
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        if (mc.player == null || mc.level == null) { w = h = 0; return; }
        load(mc, editor);
        if (target == null && !editor) { w = h = 0; return; }

        runtimeScale = 1;
        motion = target == null ? previewMotion : motions.computeIfAbsent(target, key -> new Motion());
        motion.update(hp, hp+absorb, target == null ? 0 : target.hurtTime, System.nanoTime());
        StringBuilder labels = new StringBuilder();
        for (var group : List.of(heldEnch,armorEnch)) for (String e : group) {
            String shortName = abbreviate(e, 3);
            for (int n = 4; n < 7 && shared(e, shortName, n - 1); n++) shortName = abbreviate(e, n);
            if (HudStyle.width(FACE,labels+"  "+shortName,5f)>99) { labels.append(" +"); break; }
            if (!labels.isEmpty()) labels.append("  ");
            labels.append(shortName);
        }
        enchants = labels.toString();
        w = 115;
        mainHeight = enchants.isEmpty() ? 40 : 48;
        h = mainHeight;
        boolean leftMain = target != null && target.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        ItemStack held = showHeld.get() ? main : ItemStack.EMPTY;
        ItemStack secondary = showOffhand.get() ? off : ItemStack.EMPTY;
        gear[0] = leftMain ? held : secondary;
        gear[5] = leftMain ? secondary : held;
        for (int i = 0; i < 4; i++) gear[i+1] = showArmor.get() ? armor[i] : ItemStack.EMPTY;
        if (ArmorHud.equipped(gear)) h += 3 + ArmorHud.height(gear) * ARMOR_SCALE;
    }

    private String dist() {
        return String.format(java.util.Locale.ROOT, "%.1fm", dist);
    }

    private static int hpColor(float ratio) {
        return ratio > .6f ? HudStyle.GREEN : ratio > .3f ? HudStyle.AMBER : HudStyle.RED;
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        HudStyle.panel(ctx, x, y, w, mainHeight, alpha);
        if (h > mainHeight) ArmorHud.strip(ctx, gear, x + (w - ArmorHud.width(gear, true) * ARMOR_SCALE) / 2,
                y + mainHeight + 3, alpha, ARMOR_SCALE, 16f, true);
        float t = motion.hit == 0 || !Theme.guiAnimations() ? 1 : Math.min(1,(System.nanoTime()-motion.hit)/420000000f);
        float kick = (float)Math.sin(t*Math.PI)*(1-t);
        var face = target instanceof net.minecraft.client.player.AbstractClientPlayer p ? p : Minecraft.getInstance().player;
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x+20,y+20);
        pose.rotate(-.25f*kick);
        pose.scale(1+.23f*kick,1-.56f*kick);
        net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(ctx,face.getSkin(),-15,-15,30);
        pose.popMatrix();
        if (t<1) for (int i=0;i<10;i++) {
            double a = i*Math.PI*.2;
            float radius = 10+t*(14+i%3*5);
            RenderUtils.dot(ctx,x+20+(float)Math.cos(a)*radius,y+20+(float)Math.sin(a)*radius+6*t*t,
                    1.6f*(1-t),HudStyle.a(i%2==0?Theme.accent():HudStyle.RED,alpha*(1-t)));
        }
        float px=x+40, cy=y+5;
        int ink=HudStyle.a(HudStyle.INK,alpha);
        if (showName.get()) HudStyle.text(ctx,FACE,name,px,cy+6,ink,
                Math.min(7.5f,(showDistance.get()?48:69)/Math.max(.01f,HudStyle.width(FACE,name,1))));
        if (showDistance.get()) HudStyle.text(ctx,FACE,dist(),x+w-5-HudStyle.width(FACE,dist(),5.5f),cy+6,HudStyle.a(HudStyle.MUTED,alpha),5.5f);
        if (showHealth.get()) {
            if (motion.shownHp<0) motion.shownHp=hp;
            motion.shownHp+=(hp-motion.shownHp)*(1-(float)Math.exp(-dt*14));
            float ratio=Math.clamp(motion.shownHp/max,0f,1f);
            int color=HudStyle.a(hpColor(ratio),alpha);
            RenderUtils.rounded(ctx,px,cy+17,45,3,1.5f,HudStyle.a(0x40ffffff,alpha));
            if (ratio>0) RenderUtils.rounded(ctx,px,cy+17,45*ratio,3,1.5f,color);
            String life=String.format(java.util.Locale.ROOT,"%.1f",hp+absorb);
            HudStyle.text(ctx,FACE,life,px+48,cy+18.5f,color,6);
        }
        if (!enchants.isEmpty()) HudStyle.text(ctx,FACE,enchants,x+6,y+41,HudStyle.a(Theme.accent(),alpha),5);
    }
}
