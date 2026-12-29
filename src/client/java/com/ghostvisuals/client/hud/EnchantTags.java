package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The enchantments of one item as short lines under its icon: "Prot 4" or "P4", the ones that matter in a fight
 * first. A level in the accent colour is the highest one the enchantment can have.
 */
final class EnchantTags {
    static final String[] LABELS = { "Auto", "Names", "Codes" };

    private record Tag(String name, String code, int level, boolean max, boolean curse, int order) {}

    /** id, the word players use, its short code; listed by how much it matters in a fight. */
    private static final String[][] KNOWN = {
            {"protection", "Prot", "P"}, {"sharpness", "Sharp", "S"}, {"density", "Dens", "D"}, {"breach", "Brch", "B"},
            {"power", "Pow", "Pw"}, {"blast_protection", "Blast", "BP"}, {"fire_protection", "FireP", "FP"},
            {"projectile_protection", "Proj", "PP"}, {"wind_burst", "Wind", "W"}, {"lunge", "Lunge", "Ln"},
            {"fire_aspect", "Fire", "FA"}, {"flame", "Flame", "F"}, {"knockback", "KB", "K"}, {"punch", "Punch", "Pu"},
            {"quick_charge", "Quick", "QC"}, {"multishot", "Multi", "Ms"}, {"piercing", "Pierc", "Pi"},
            {"impaling", "Impal", "Im"}, {"riptide", "Ript", "R"}, {"channeling", "Chan", "Ch"}, {"loyalty", "Loyal", "Lo"},
            {"feather_falling", "FF", "FF"}, {"thorns", "Thorn", "T"}, {"unbreaking", "Unb", "U"}, {"mending", "Mend", "M"},
            {"infinity", "Inf", "In"}, {"sweeping_edge", "Sweep", "SE"}, {"looting", "Loot", "L"},
            {"efficiency", "Eff", "E"}, {"silk_touch", "Silk", "ST"}, {"fortune", "Fort", "Fo"},
            {"swift_sneak", "Swift", "SS"}, {"soul_speed", "Soul", "So"}, {"depth_strider", "Depth", "DS"},
            {"frost_walker", "Frost", "FW"}, {"respiration", "Resp", "Re"}, {"aqua_affinity", "Aqua", "A"},
            {"smite", "Smite", "Sm"}, {"bane_of_arthropods", "Bane", "BA"}, {"luck_of_the_sea", "Luck", "LS"},
            {"lure", "Lure", "Lu"}, {"binding_curse", "Bind", "CB"}, {"vanishing_curse", "Van", "CV"},
    };
    private static final Msdf.Face FACE = Msdf.Face.MEDIUM;
    private static final int CURSE = 0xFFFF6B6B;
    private static final Map<ItemEnchantments, List<Tag>> CACHE = new HashMap<>();

    /** How the lines look: words or codes, and how many of them before the rest becomes "+2". */
    record Look(boolean codes, int limit) {
        float em() { return codes ? 8.5f : 6f; }
        float line() { return codes ? 8f : 6.5f; }
    }

    private EnchantTags() {}

    private static List<Tag> of(ItemStack item) {
        if (item.isEmpty()) return List.of();
        ItemEnchantments all = item.getEnchantments();
        if (all.isEmpty()) return List.of();
        List<Tag> tags = CACHE.get(all);
        if (tags != null) return tags;
        if (CACHE.size() > 200) CACHE.clear();
        tags = new ArrayList<>();
        for (var e : all.entrySet()) {
            String id = e.getKey().getRegisteredName();
            id = id.substring(id.indexOf(':') + 1);
            int level = e.getIntValue(), most = e.getKey().value().getMaxLevel();
            String name = null, code = null;
            int order = 0;
            for (; order < KNOWN.length; order++) if (KNOWN[order][0].equals(id)) { name = KNOWN[order][1]; code = KNOWN[order][2]; break; }
            if (name == null) {
                // from a mod or a data pack: the beginning of its own name
                String own = e.getKey().value().description().getString().trim();
                name = cut(own, 5);
                code = cut(own, 2);
            }
            tags.add(new Tag(name, code, most == 1 && level == 1 ? 0 : level, level >= most, id.endsWith("_curse"), order));
        }
        tags.sort(Comparator.comparingInt(Tag::order));
        CACHE.put(all, tags);
        return tags;
    }

    private static String cut(String text, int letters) {
        return text.codePointCount(0, text.length()) <= letters ? text : text.substring(0, text.offsetByCodePoints(0, letters)).trim();
    }

    private static int rows(int tags, int limit) {
        return tags > limit ? limit + 1 : tags;
    }

    /** The space the lines of one item need, 0 without enchantments. */
    static float height(ItemStack item, Look look) {
        int rows = look == null ? 0 : rows(of(item).size(), look.limit());
        return rows == 0 ? 0 : rows * look.line() + 2f;
    }

    static void draw(GuiGraphicsExtractor ctx, ItemStack item, Look look, float cx, float top, float room, float alpha) {
        List<Tag> tags = of(item);
        float cy = top + look.line() / 2;
        for (int i = 0; i < Math.min(tags.size(), look.limit()); i++, cy += look.line()) {
            Tag tag = tags.get(i);
            String name = look.codes() ? tag.code() : tag.name(), level = tag.level() == 0 ? "" : Integer.toString(tag.level());
            float gap = level.isEmpty() ? 0 : look.codes() ? .04f : .2f;
            float first = HudStyle.width(FACE, name, 1), wide = first + gap + HudStyle.width(FACE, level, 1);
            float em = Math.min(look.em(), room / Math.max(.01f, wide)), x = cx - wide * em / 2;
            int ink = tag.curse() ? CURSE : HudStyle.INK, number = tag.max() ? Theme.accent() : HudStyle.MUTED;
            HudStyle.text(ctx, FACE, name, x, cy, HudStyle.a(level.isEmpty() && !tag.curse() ? Theme.accent() : ink, alpha), em);
            if (!level.isEmpty()) HudStyle.text(ctx, FACE, level, x + (first + gap) * em, cy, HudStyle.a(number, alpha), em);
        }
        if (tags.size() > look.limit()) {
            String more = "+" + (tags.size() - look.limit());
            float em = look.em() * .92f;
            HudStyle.text(ctx, FACE, more, cx - HudStyle.width(FACE, more, em) / 2, cy, HudStyle.a(HudStyle.MUTED, alpha), em);
        }
    }

    /** Enchants an example item for the HUD editor. */
    @SafeVarargs static ItemStack example(ItemStack item, int level, ResourceKey<Enchantment>... keys) {
        var level0 = Minecraft.getInstance().level;
        if (level0 == null) return item;
        var known = level0.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (var key : keys) known.get(key).ifPresent(e -> item.enchant(e, Math.min(level, e.value().getMaxLevel())));
        return item;
    }
}
