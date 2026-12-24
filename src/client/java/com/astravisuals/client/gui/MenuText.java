package com.astravisuals.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/** Words and lettering shared by the Ghost menus. */
final class MenuText {

    private MenuText() {}

    static boolean polish() {
        return Minecraft.getInstance().options.languageCode.startsWith("pl");
    }

    static String tr(String pl, String en) {
        return polish() ? pl : en;
    }

    /** Cuts a text to the room it has, ending in an ellipsis. */
    static String fit(Msdf.Face face, String text, float room, float size) {
        if (text == null) return "";
        if (RenderUtils.stringWidth(face, text) * size <= room) return text;
        int low = 0, high = text.length();
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (RenderUtils.stringWidth(face, text.substring(0, mid) + "...") * size <= room) low = mid;
            else high = mid - 1;
        }
        if (low > 0 && Character.isHighSurrogate(text.charAt(low - 1))) low--;
        return text.substring(0, low).stripTrailing() + "...";
    }

    /** Text without the game's old colour codes. */
    static String plain(Component text) {
        return text == null ? "" : text.getString().replaceAll("§.", "").replaceAll("\\s+", " ").strip();
    }

    /**
     * A server's own message in the game's lettering, colours kept. Servers centre their messages with leading
     * spaces, which would push them out of a narrow row, so every line starts at its first letter.
     */
    static List<FormattedCharSequence> lines(Component text, float room, float scale, int most) {
        List<MutableComponent> rows = new ArrayList<>();
        rows.add(Component.empty());
        boolean[] blank = {true};
        text.visit((style, part) -> {
            String carry = "";
            String[] pieces = part.split("\n", -1);
            for (int i = 0; i < pieces.length; i++) {
                if (i > 0) {
                    rows.add(Component.empty());
                    blank[0] = true;
                }
                String piece = carry + pieces[i];
                carry = codes(piece);
                for (String cut = piece; blank[0]; piece = cut) {
                    cut = piece.replaceAll("^((?:§.)*)\\s+", "$1");
                    if (cut.equals(piece)) break;
                }
                if (!piece.replaceAll("§.", "").isBlank()) blank[0] = false;
                if (!piece.isEmpty()) rows.getLast().append(Component.literal(piece).withStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (MutableComponent row : rows) {
            if (row.getString().replaceAll("§.", "").isBlank()) continue;
            for (FormattedCharSequence line : font.split(row, Math.max(8, (int) (room / scale)))) {
                if (lines.size() < most) lines.add(line);
            }
        }
        return lines;
    }

    /** The old colour codes still in force at the end of a text. */
    private static String codes(String text) {
        String active = "";
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != '§') continue;
            char code = Character.toLowerCase(text.charAt(++i));
            if (code == 'r') active = "";
            else if (code >= '0' && code <= '9' || code >= 'a' && code <= 'f') active = "§" + code;
            else active += "§" + code;
        }
        return active;
    }

    static void draw(GuiGraphicsExtractor ctx, FormattedCharSequence line, float x, float y, float scale, int color) {
        if (color >>> 24 < 5) return;
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().scale(scale, scale);
        ctx.text(Minecraft.getInstance().font, line, 0, 0, color, true);
        ctx.pose().popMatrix();
    }

    /** 1234 becomes "1 234". */
    static String number(int n) {
        String digits = String.valueOf(n);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) out.append(' ');
            out.append(digits.charAt(i));
        }
        return out.toString();
    }

    /** The Polish form for a count: 1 serwer, 2 serwery, 5 serwerów. */
    static String count(int n, String one, String few, String many) {
        if (n == 1) return one;
        int tens = n % 100, last = n % 10;
        return last >= 2 && last <= 4 && (tens < 12 || tens > 14) ? few : many;
    }

    /** How long ago something was, in words. */
    static String ago(long at) {
        long minutes = (System.currentTimeMillis() - at) / 60_000L;
        if (minutes < 1) return tr("przed chwilą", "just now");
        if (minutes < 60) return minutes + tr(" min temu", " min ago");
        Calendar then = Calendar.getInstance(), day = Calendar.getInstance();
        then.setTimeInMillis(at);
        for (int back = 0; back < 7; back++) {
            if (then.get(Calendar.YEAR) == day.get(Calendar.YEAR)
                    && then.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR)) {
                String time = new SimpleDateFormat("HH:mm").format(new Date(at));
                if (back == 0) return tr("dziś ", "today ") + time;
                if (back == 1) return tr("wczoraj ", "yesterday ") + time;
                return back + tr(" dni temu", " days ago");
            }
            day.add(Calendar.DAY_OF_YEAR, -1);
        }
        return new SimpleDateFormat(polish() ? "d.MM.yyyy" : "d MMM yyyy", java.util.Locale.ENGLISH).format(new Date(at));
    }
}
