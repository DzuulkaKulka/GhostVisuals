package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The server sidebar on a HUD panel: same lines, fonts and colours as the game, but glass and movable. */
final class ScoreboardHud extends HudElement {
    private static final int LINE_H = 9, PAD_X = 5, PAD_Y = 4, HEAD = 4;
    private static final int TITLE_H = 13, TILE_H = 11, TILE_STEP = 12, BLANK = 4;

    private record Row(Component name, Component score, int scoreWidth) {
        /** Servers use empty lines as spacing; they get no tile. */
        boolean blank() {
            return scoreWidth == 0 && name.getString().replaceAll("\\u00a7.", "").isBlank();
        }
    }

    private final com.ghostvisuals.client.module.setting.ModeSetting style = option(HudStyle.tileSetting());

    private final List<Row> rows = new ArrayList<>();
    private Component title = Component.empty();

    ScoreboardHud(BooleanSetting visible) {
        super("scoreboard", "Scoreboard", visible, H.RIGHT, V.CENTER, 2, 0, null);
    }

    @Override public boolean replacesGame() {
        return true;
    }

    /** Until it is moved, the panel grows like the vanilla sidebar (mostly upwards from the middle). */
    @Override public float anchorY(int sh) {
        if (va != V.CENTER || oy != 0f) return super.anchorY(sh);
        if (style.getIndex() == 1) return sh / 2f + (h - TITLE_H) / 3f * drawScale() - sh();
        return sh / 2f + (rows.size() * LINE_H / 3f + PAD_Y) * drawScale() - sh();
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        w = h = 0;
        rows.clear();
        Objective objective = objective(mc);
        Font font = mc.font;
        if (objective != null) {
            Scoreboard board = objective.getScoreboard();
            NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
            board.listPlayerScores(objective).stream()
                    .filter(entry -> !entry.isHidden())
                    .sorted(Comparator.comparing(PlayerScoreEntry::value).reversed()
                            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
                    .limit(15L)
                    .forEach(entry -> {
                        Component name = PlayerTeam.formatNameForTeam(board.getPlayersTeam(entry.owner()), entry.ownerName());
                        Component score = entry.formatValue(format);
                        rows.add(new Row(name, score, font.width(score)));
                    });
            title = objective.getDisplayName();
        } else if (editor) {
            title = Component.literal(Lang.t("Scoreboard"));
            for (int i = 3; i >= 1; i--) {
                Component score = Component.literal(Integer.toString(i)).withColor(0xFF5555);
                rows.add(new Row(Component.literal(Lang.t("Line ") + (4 - i)), score, font.width(score)));
            }
        } else {
            return;
        }
        int text = font.width(title);
        for (Row row : rows)
            text = Math.max(text, font.width(row.name) + (row.scoreWidth > 0 ? font.width(": ") + row.scoreWidth : 0));
        w = text + PAD_X * 2;
        h = PAD_Y * 2 + LINE_H + HEAD + rows.size() * LINE_H;
        if (style.getIndex() == 1) {
            h = TITLE_H;
            for (Row row : rows) h += row.blank() ? BLANK : TILE_STEP;
        }
    }

    /** Same choice as the game: the team-coloured sidebar first, then the normal one. */
    private static Objective objective(Minecraft mc) {
        if (mc.level == null || mc.player == null) return null;
        Scoreboard board = mc.level.getScoreboard();
        Objective objective = null;
        PlayerTeam team = board.getPlayersTeam(mc.player.getScoreboardName());
        if (team != null && team.getColor().isPresent())
            objective = board.getDisplayObjective(team.getColor().get().displaySlot());
        return objective != null ? objective : board.getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        boolean tiles = style.getIndex() == 1;
        if (!tiles) HudStyle.panel(ctx, x, y, w, h, alpha);
        Font font = Minecraft.getInstance().font;
        int ink = HudStyle.a(0xFFFFFFFF, alpha);
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (tiles) {
            HudStyle.tile(ctx, 0, 0, w, TITLE_H, alpha);
            ctx.text(font, title, ((int) w - font.width(title)) / 2, 3, ink, false);
            int top = TITLE_H + 1;
            for (Row row : rows) {
                if (row.blank()) {
                    top += BLANK;
                    continue;
                }
                HudStyle.tile(ctx, 0, top, w, TILE_H, alpha);
                ctx.text(font, row.name, PAD_X, top + 2, ink, false);
                ctx.text(font, row.score, (int) w - PAD_X - row.scoreWidth, top + 2, ink, false);
                top += TILE_STEP;
            }
            pose.popMatrix();
            return;
        }
        ctx.text(font, title, ((int) w - font.width(title)) / 2, PAD_Y + 1, ink, false);
        int line = PAD_Y + LINE_H + HEAD + 1;
        for (Row row : rows) {
            ctx.text(font, row.name, PAD_X, line, ink, false);
            ctx.text(font, row.score, (int) w - PAD_X - row.scoreWidth, line, ink, false);
            line += LINE_H;
        }
        pose.popMatrix();
    }
}
