package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows the nearest player: health, armor, hand items and enchants. Every part can be switched off in the
 * element's options, and the panel can sit on the enemy's body or at a fixed place on the screen.
 */
final class EnemyHud extends HudElement {
    private static final Msdf.Face FACE = Msdf.Face.MEDIUM;
    private static final EquipmentSlot[] ARMOR = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
    private static EnemyHud instance;

    private final ModeSetting position = option(new ModeSetting("Position", new String[] { "On screen", "On enemy body" }, 0));
    private final ModeSetting bodies = option(new ModeSetting("Body players",
            new String[]{"1","2","3","4","5","6","7","8","9","10","15","20","Infinite"}, 0)).showWhen(this::followsWorld);
    private final ModeSetting place = option(new ModeSetting("Body place", new String[] { "Beside", "On chest" }, 0)).showWhen(this::followsWorld);
    private final NumberSetting range = option(new NumberSetting("Range", 30f, 5f, 100f, 5f, " m"));
    private final BooleanSetting showName = option(new BooleanSetting("Name", true));
    private final BooleanSetting showDistance = option(new BooleanSetting("Distance", true));
    private final BooleanSetting showHealth = option(new BooleanSetting("Health", true));
    private final BooleanSetting showArmor = option(new BooleanSetting("Armor", true));
    private final BooleanSetting showHeld = option(new BooleanSetting("Held item", true));
    private final BooleanSetting showOffhand = option(new BooleanSetting("Offhand", true));
    private final BooleanSetting showHeldEnch = option(new BooleanSetting("Held enchants", true)).showWhen(() -> showHeld.get() || showOffhand.get());
    private final BooleanSetting showArmorEnch = option(new BooleanSetting("Armor enchants", true)).showWhen(showArmor::get);
    private final ModeSetting enchLabels = option(new ModeSetting("Enchant labels", EnchantTags.LABELS, 0)).showWhen(this::enchanted);
    private final NumberSetting enchPerItem = option(new NumberSetting("Enchants per item", 4f, 1f, 7f, 1f, "")).showWhen(this::enchanted);

    private boolean enchanted() {
        return (showHeldEnch.isShown() && showHeldEnch.get())
                || (showArmorEnch.isShown() && showArmorEnch.get());
    }

    private static final class Motion {
        float life = Float.NaN;
        /** What the health bar draws now: health, absorption, health before the last hits, and its full length. */
        float shownHp, shownAbsorb, trail, full;
        int hurt, hits;
        long hit, seen;
        /** Where the panel sits: offset from the body's middle, size, and how far it has popped in. */
        float ox, oy, size, pop, panelHeight;
        boolean left;
        long laid, visible;

        void update(float hp, float max, float absorb, int hurtTime, long now) {
            float total = hp + absorb;
            if (seen == 0 || now - seen > 500_000_000L) {
                shownHp = trail = hp;
                shownAbsorb = absorb;
                full = Math.max(max, total);
                hit = 0;
                hurt = 0;
                life = total;
            }
            if (hurtTime > hurt || (total < life && (hit == 0 || now-hit > 150_000_000L))) {
                hit = now;
                hits++;
            }
            hurt = hurtTime;
            life = total;
            seen = now;
        }

        /** Moves the bar towards the real values; the lost part waits a moment after a hit before it drains. */
        void ease(float hp, float max, float absorb, float dt) {
            boolean still = !Theme.guiAnimations();
            float k = still ? 1 : 1 - (float) Math.exp(-dt * 14);
            shownHp += (hp - shownHp) * k;
            shownAbsorb += (absorb - shownAbsorb) * k;
            full += (Math.max(max, hp + absorb) - full) * k;
            if (still || trail < shownHp) trail = shownHp;
            else if (System.nanoTime() - hit > 250_000_000L) trail += (shownHp - trail) * (1 - (float) Math.exp(-dt * 7));
        }
    }
    private static final java.util.WeakHashMap<Player,Motion> MOTIONS = new java.util.WeakHashMap<>();
    private final Motion previewMotion = new Motion();
    private Motion motion = previewMotion;
    private Player bodyTarget;

    /** The players whose bodies carry a panel, nearest first. */
    private List<Player> bodyTargets(Minecraft mc, int sw, int sh) {
        int limit = bodies.get().equals("Infinite") ? Integer.MAX_VALUE : Integer.parseInt(bodies.get());
        double maxSq = range.get()*range.get();
        List<Player> candidates = new ArrayList<>();
        for (Player player : mc.level.players()) {
            if (possible(mc, player, maxSq) && EnemyAnchor.body(player,sw,sh) != null) candidates.add(player);
        }
        candidates.sort(java.util.Comparator.comparingDouble(player -> mc.player.distanceToSqr(player)));
        List<Player> selected = new ArrayList<>();
        long now = System.nanoTime();
        for (Player player : candidates) {
            if (!visible(mc, player, now)) continue;
            selected.add(player);
            if (selected.size() == limit) break;
        }
        return selected;
    }

    private static boolean possible(Minecraft mc, Player player, double maxSq) {
        return player != mc.player && !com.ghostvisuals.client.module.modules.visuals.KillEffects.isBody(player)
                && !player.isSpectator() && player.isAlive() && !player.isRemoved()
                && !player.isInvisibleTo(mc.player) && mc.player.distanceToSqr(player) <= maxSq;
    }

    private static boolean visible(Minecraft mc, Player player, long now) {
        Motion m = MOTIONS.computeIfAbsent(player, key -> new Motion());
        if (mc.player.hasLineOfSight(player)) m.visible = now;
        // a corner or a fence post crossing the view must not blink the panel away
        else return m.visible != 0 && now - m.visible <= 300_000_000L;
        return true;
    }

    private static java.lang.ref.WeakReference<Player> viewed = new java.lang.ref.WeakReference<>(null);
    private static long viewedAt;

    /** The nearest player on the screen; stays for a moment after the last one leaves the view. */
    private static Player inView(Minecraft mc, double range) {
        var window = mc.getWindow();
        int sw = window.getGuiScaledWidth(), sh = window.getGuiScaledHeight();
        long now = System.nanoTime();
        Player last = viewed.get(), best = null;
        double limit = range * range, closest = Double.MAX_VALUE;
        for (Player player : mc.level.players()) {
            if (!possible(mc, player, limit)) continue;
            // two players at about the same distance must not swap all the time
            double distance = mc.player.distanceTo(player) - (player == last ? .5 : 0);
            if (distance >= closest || EnemyAnchor.body(player, sw, sh) == null || !visible(mc, player, now)) continue;
            best = player;
            closest = distance;
        }
        if (best != null) {
            if (best != last) viewed = new java.lang.ref.WeakReference<>(best);
            viewedAt = now;
            return best;
        }
        return last != null && last.level() == mc.level && now - viewedAt < 1_000_000_000L && possible(mc, last, limit) ? last : null;
    }

    /** Who the Enemy HUD is showing now; the nearest visible player when the HUD is switched off. */
    static List<Player> targets() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return List.of();
        EnemyHud hud = instance;
        boolean shown = hud != null && hud.isShown() && com.ghostvisuals.client.module.modules.visuals.Hud.isActive();
        if (shown && hud.followsWorld()) {
            var window = mc.getWindow();
            return hud.bodyTargets(mc, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        }
        Player nearest = inView(mc, shown ? hud.range.get() : 30);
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
        if (MOTIONS.get(player).pop < .05f) return;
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
            Motion m = MOTIONS.computeIfAbsent(p, key -> new Motion());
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

    private EnchantTags.Look look;
    private Player target;
    private String name = "";
    private float dist, hp, max, absorb;
    private float mainHeight;
    private static final float ARMOR_SCALE = .9f;
    private final ItemStack[] gear = new ItemStack[6];
    private final ItemStack[] armor = new ItemStack[4];
    private ItemStack main = ItemStack.EMPTY, off = ItemStack.EMPTY;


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

    /** Which lines the item in the given place of the strip gets: 0 and 5 are the hands. */
    private EnchantTags.Look look(int slot) {
        return (slot == 0 || slot == 5 ? showHeldEnch : showArmorEnch).get() ? look : null;
    }

    private void load(Minecraft mc, boolean editor) {
        target = editor ? null : bodyTarget != null ? bodyTarget : inView(mc, range.get());
        if (target != null) {
            name = target.getName().getString();
            // Servers name some NPCs with color codes only.
            if (name.indexOf('\u00a7') >= 0) {
                name = name.replaceAll("\u00a7.?", "").trim();
                if (name.isEmpty()) name = "NPC";
            }
            dist = mc.player.distanceTo(target);
            hp = target.getHealth();
            max = Math.max(1f, target.getMaxHealth());
            absorb = target.getAbsorptionAmount();
            for (int i = 0; i < 4; i++) armor[i] = target.getItemBySlot(ARMOR[i]);
            main = target.getMainHandItem();
            off = target.getOffhandItem();
        } else if (editor) {
            name = Lang.t("Enemy");
            dist = 4.2f;
            hp = 14f;
            max = 20f;
            absorb = 4f;
            armor[0] = worn(Items.DIAMOND_HELMET);
            armor[1] = worn(Items.DIAMOND_CHESTPLATE);
            armor[2] = worn(Items.IRON_LEGGINGS);
            armor[3] = worn(Items.DIAMOND_BOOTS);
            main = EnchantTags.example(new ItemStack(Items.DIAMOND_SWORD), 5, Enchantments.SHARPNESS, Enchantments.FIRE_ASPECT, Enchantments.UNBREAKING);
            off = EnchantTags.example(new ItemStack(Items.SHIELD), 3, Enchantments.UNBREAKING, Enchantments.MENDING);
        }
    }

    private static ItemStack worn(net.minecraft.world.item.Item item) {
        return EnchantTags.example(new ItemStack(item), 4, Enchantments.PROTECTION, Enchantments.UNBREAKING, Enchantments.MENDING);
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        if (mc.player == null || mc.level == null) { w = h = 0; return; }
        load(mc, editor);
        if (target == null && !editor) { w = h = 0; return; }

        runtimeScale = 1;
        motion = target == null ? previewMotion : MOTIONS.computeIfAbsent(target, key -> new Motion());
        motion.update(hp, max, absorb, target == null ? 0 : target.hurtTime, System.nanoTime());
        // a panel on a body is small, so it gets the short codes in a bigger size
        look = new EnchantTags.Look(enchLabels.getIndex() == 0 ? followsWorld() : enchLabels.getIndex() == 2, Math.round(enchPerItem.get()));
        w = 115;
        mainHeight = 40;
        h = mainHeight;
        boolean leftMain = target != null && target.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        ItemStack held = showHeld.get() ? main : ItemStack.EMPTY;
        ItemStack secondary = showOffhand.get() ? off : ItemStack.EMPTY;
        gear[0] = leftMain ? held : secondary;
        gear[5] = leftMain ? secondary : held;
        for (int i = 0; i < 4; i++) gear[i+1] = showArmor.get() ? armor[i] : ItemStack.EMPTY;
        if (ArmorHud.equipped(gear)) h += 3 + ArmorHud.height(gear, this::look) * ARMOR_SCALE;
    }

    private String dist() {
        return String.format(java.util.Locale.ROOT, "%.1fm", dist);
    }

    private static final int ABSORB = 0xFFFFC93C;

    /** 20 instead of 20.0, but 17.5 stays exact. */
    private static String points(float value) {
        float tenth = Math.round(value * 10) / 10f;
        return tenth == (int) tenth ? Integer.toString((int) tenth) : Float.toString(tenth);
    }

    /** Health fills the bar from the left in the client colour, absorption from the right in yellow. */
    private void health(GuiGraphicsExtractor ctx, float x, float cy, float alpha, float dt, boolean body) {
        motion.ease(hp, max, absorb, dt);
        float length = 45, bar = body ? 5 : 3.5f, top = cy - bar / 2;
        float full = Math.max(1, motion.full);
        float extra = motion.shownAbsorb < .05f ? 0 : Math.max(bar * Math.min(1, motion.shownAbsorb), length * Math.min(1, motion.shownAbsorb / full));
        float room = length - extra - Math.min(1, extra);
        float life = Math.min(room, length * motion.shownHp / full), lost = Math.min(room, length * motion.trail / full);
        RenderUtils.rounded(ctx, x, top, length, bar, bar / 2, HudStyle.a(0x40ffffff, alpha));
        if (lost - life > .3f) RenderUtils.rounded(ctx, x, top, lost, bar, Math.min(bar, lost) / 2, HudStyle.a(0xA0ffffff, alpha));
        if (life > .1f) RenderUtils.rounded(ctx, x, top, life, bar, Math.min(bar, life) / 2, HudStyle.a(Theme.accent(), alpha));
        if (extra > 0) RenderUtils.rounded(ctx, x + length - extra, top, extra, bar, Math.min(bar, extra) / 2, HudStyle.a(ABSORB, alpha));

        String main = points(hp), more = absorb > 0 ? "+" + points(absorb) : "";
        float unit = HudStyle.width(FACE, main, 1), wide = unit + (more.isEmpty() ? 0 : .2f + HudStyle.width(FACE, more, 1));
        float em = Math.min(body ? 7.5f : 6.5f, 23 / Math.max(.01f, wide));
        HudStyle.text(ctx, FACE, main, x + 48, cy, HudStyle.a(Theme.accent(), alpha), em);
        if (!more.isEmpty()) HudStyle.text(ctx, FACE, more, x + 48 + (unit + .2f) * em, cy, HudStyle.a(ABSORB, alpha), em);
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        HudStyle.panel(ctx, x, y, w, mainHeight, alpha);
        // on a body the background is the busy world itself, so the panel is a bit darker and the health bigger
        boolean body = bodyTarget != null;
        if (body && HudStyle.glass()) RenderUtils.rounded(ctx, x, y, w, mainHeight, HudStyle.radius(mainHeight), HudStyle.a(0x48000000, alpha));
        if (h > mainHeight) ArmorHud.strip(ctx, gear, x + (w - ArmorHud.width(gear, true) * ARMOR_SCALE) / 2,
                y + mainHeight + 3, alpha, ARMOR_SCALE, 16f, true, this::look);
        float since = motion.hit == 0 || !Theme.guiAnimations() ? -1 : (System.nanoTime() - motion.hit) * 1e-9f;
        var face = target instanceof net.minecraft.client.player.AbstractClientPlayer p ? p : Minecraft.getInstance().player;
        EnemyHitFx.draw(ctx, face, x + 20, y + 20, since, motion.hits, alpha);
        float px=x+40, cy=y+5;
        int ink=HudStyle.a(HudStyle.INK,alpha);
        if (showName.get()) HudStyle.text(ctx,FACE,name,px,cy+6,ink,
                Math.min(7.5f,(showDistance.get()?48:69)/Math.max(.01f,HudStyle.width(FACE,name,1))));
        if (showDistance.get()) HudStyle.text(ctx,FACE,dist(),x+w-5-HudStyle.width(FACE,dist(),5.5f),cy+6,HudStyle.a(HudStyle.MUTED,alpha),5.5f);
        if (showHealth.get()) health(ctx, px, cy+18.5f, alpha, dt, body);
        EnemyHitFx.burst(ctx, x + 20, y + 20, since, motion.hits, alpha);
    }
}
