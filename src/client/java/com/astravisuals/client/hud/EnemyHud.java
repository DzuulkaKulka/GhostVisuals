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
    private final ModeSetting place = option(new ModeSetting("Body place", new String[] { "Beside", "On chest" }, 0));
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
        /** Where the panel sits: offset from the body's middle, size, and how far it has popped in. */
        float ox, oy, size, pop, panelHeight;
        boolean left;
        long laid, visible;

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
            if (EnemyAnchor.body(player,sw,sh) != null) candidates.add(player);
        }
        candidates.sort(java.util.Comparator.comparingDouble(player -> mc.player.distanceToSqr(player)));
        List<Player> selected = new ArrayList<>();
        long now = System.nanoTime();
        for (Player player : candidates) {
            Motion m = motions.computeIfAbsent(player, key -> new Motion());
            if (mc.player.hasLineOfSight(player)) m.visible = now;
            // a corner or a fence post crossing the view must not blink the panel away
            else if (m.visible == 0 || now - m.visible > 300_000_000L) continue;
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
        try {
            Player focus = layout(mc, selected, sw, sh);
            // Paint distant panels first so the closest one wins overlaps, and the one being fought last.
            for (int i=selected.size()-1; i>=0; --i) if (selected.get(i) != focus) paint(selected.get(i), render);
            if (focus != null) paint(focus, render);
            else { w = h = 0; target = null; }
        } finally {
            bodyTarget = null;
        }
    }

    private void paint(Player player, Runnable render) {
        if (motions.get(player).pop < .05f) return;
        bodyTarget = player;
        render.run();
    }

    private Player focused;

    /**
     * Gives every panel a readable size and a free spot next to its body. The player closest to the crosshair
     * gets the biggest panel and is placed first; the rest move out of its way.
     */
    private Player layout(Minecraft mc, List<Player> players, int sw, int sh) {
        if (players.isEmpty()) return focused = null;
        long now = System.nanoTime();
        Player focus = players.get(0);
        double best = 14;
        for (Player p : players) {
            double angle = EnemyAnchor.angle(p) * (p == focused ? .7 : 1);
            if (angle < best) { best = angle; focus = p; }
        }
        focused = focus;
        List<Player> order = new ArrayList<>(players);
        order.remove(focus);
        order.add(0, focus);
        List<float[]> taken = new ArrayList<>();
        for (Player p : order) {
            Motion m = motions.computeIfAbsent(p, key -> new Motion());
            EnemyAnchor.Body body = EnemyAnchor.body(p, sw, sh);
            if (body == null) { m.pop = 0; continue; }
            if (m.panelHeight == 0) {
                bodyTarget = p;
                measure(mc, false);
                m.panelHeight = h;
            }
            boolean main = p == focus;
            float near = 1 - Math.clamp((body.distance() - 4) / 21, 0f, 1f);
            float size = Math.max((.5f + .3f * near) * (main ? 1 : .75f), (main ? .62f : .5f) / Math.max(.1f, scale));
            boolean fresh = m.laid == 0 || now - m.laid > 500_000_000L;
            float dt = fresh ? 0 : Math.min(.1f, (now - m.laid) * 1e-9f);
            m.laid = now;
            float pw = 115 * scale * size, ph = m.panelHeight * scale * size;

            float x, y = body.chestY() - ph / 2;
            if (place.getIndex() == 0) {
                float right = body.right() + 4, left = body.left() - 4 - pw;
                boolean fitsRight = right + pw <= sw - 2, fitsLeft = left >= 2;
                if (fresh) m.left = false;
                // switch sides only when the current one has no room
                if (m.left ? !fitsLeft && fitsRight : !fitsRight && fitsLeft) m.left = !m.left;
                x = m.left ? left : right;
            } else x = body.x() - pw / 2;
            x = Math.clamp(x, 0f, Math.max(0f, sw - pw));
            // the name above the head stays readable, also when looking from above
            float[] tag = body.tag();
            if (tag != null && x < tag[2] && x + pw > tag[0] && y < tag[3] && y + ph > tag[1]) y = tag[3] + 2;
            y = Math.clamp(y, 0f, Math.max(0f, sh - ph));
            float free = freeY(taken, x, y, pw, ph, sh);
            boolean room = main || Math.abs(free - y) <= ph * 1.6f;
            if (room) {
                y = free;
                taken.add(new float[] {x, y, x + pw, y + ph});
                // smaller panels do not cover the player being fought
                if (main && body.right() - body.left() < sw * .3f)
                    taken.add(new float[] {body.left(), body.top(), body.right(), body.bottom()});
            }

            float k = fresh || !Theme.guiAnimations() ? 1 : 1 - (float) Math.exp(-dt * 14);
            m.ox += (x + pw / 2 - body.x() - m.ox) * k;
            m.oy += (y + ph / 2 - body.y() - m.oy) * k;
            m.size += (size - m.size) * k;
            if (fresh) m.pop = Theme.guiAnimations() ? .3f : 1;
            m.pop += ((room ? 1 : 0) - m.pop) * (Theme.guiAnimations() ? 1 - (float) Math.exp(-dt * 16) : 1);
        }
        return focus;
    }

    /** The closest height at which the panel touches none of the taken rectangles. */
    private static float freeY(List<float[]> taken, float x, float y, float w, float h, int sh) {
        float best = Float.NaN;
        for (int i = -1; i < taken.size() * 2; i++) {
            float at = i < 0 ? y : i % 2 == 0 ? taken.get(i / 2)[1] - h - 3 : taken.get(i / 2)[3] + 3;
            if (at < 0 || at + h > sh) { if (i >= 0) continue; }
            boolean clear = true;
            for (float[] r : taken) if (x < r[2] && x + w > r[0] && at < r[3] && at + h > r[1]) { clear = false; break; }
            if (clear && (Float.isNaN(best) || Math.abs(at - y) < Math.abs(best - y))) best = at;
        }
        return Float.isNaN(best) ? Float.MAX_VALUE : best;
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
        EnemyAnchor.Body body = EnemyAnchor.body(target, sw, sh);
        if (body == null) return null;
        motion.panelHeight = h;
        runtimeScale = motion.size * motion.pop;
        return new float[] { body.x() + motion.ox - sw() / 2, body.y() + motion.oy - sh() / 2 };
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
        // on a body the background is the busy world itself, so the panel is a bit darker and the health bigger
        boolean body = bodyTarget != null;
        if (body && HudStyle.glass()) RenderUtils.rounded(ctx, x, y, w, mainHeight, HudStyle.radius(mainHeight), HudStyle.a(0x48000000, alpha));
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
            float bar = body ? 5 : 3, top = cy+18.5f-bar/2;
            RenderUtils.rounded(ctx,px,top,45,bar,bar/2,HudStyle.a(0x40ffffff,alpha));
            if (ratio>0) RenderUtils.rounded(ctx,px,top,45*ratio,bar,Math.min(bar,45*ratio)/2,color);
            String life=String.format(java.util.Locale.ROOT,"%.1f",hp+absorb);
            HudStyle.text(ctx,FACE,life,px+48,cy+18.5f,color,body?7.5f:6);
        }
        if (!enchants.isEmpty()) HudStyle.text(ctx,FACE,enchants,x+6,y+41,HudStyle.a(Theme.accent(),alpha),5);
    }
}
