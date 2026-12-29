package com.ghostvisuals.client.module.modules.player;

/** Finds a name in text that may be cut into parts or by colour codes, and writes another one in its place. */
public final class NameSwap {

    private NameSwap() {
    }

    /** The parts with {@code real} replaced by {@code nick}, or null when the name is not there. */
    public static String[] swap(String[] parts, String real, String nick) {
        int total = 0;
        for (String part : parts) total += part.length();
        if (total < real.length()) return null;

        // What a reader sees: no colour codes and no borders between parts.
        StringBuilder seen = new StringBuilder(total);
        for (String part : parts) {
            for (int i = 0; i < part.length(); i++) {
                if (part.charAt(i) == '\u00a7') i++;
                else seen.append(part.charAt(i));
            }
        }
        int at = seen.indexOf(real);
        if (at < 0) return null;

        // Pieces of one style, so that a name directly after a colour change still counts as a word.
        int[] piece = new int[seen.length()];
        int n = 0, style = 0;
        for (String part : parts) {
            style++;
            for (int i = 0; i < part.length(); i++) {
                if (part.charAt(i) == '\u00a7') {
                    i++;
                    style++;
                } else piece[n++] = style;
            }
        }

        String[] letters = new String[seen.length()];
        boolean found = false;
        while (at >= 0) {
            int last = at + real.length() - 1;
            boolean whole = piece[at] == piece[last];
            boolean starts = at == 0 || !isNameChar(seen.charAt(at - 1)) || whole && piece[at - 1] != piece[at];
            boolean ends = last == seen.length() - 1 || !isNameChar(seen.charAt(last + 1))
                    || whole && piece[last + 1] != piece[last];
            if (starts && ends) {
                found = true;
                // Each old letter gives its place and colour to its share of the new name.
                for (int i = 0; i < real.length(); i++)
                    letters[at + i] = nick.substring(i * nick.length() / real.length(),
                            (i + 1) * nick.length() / real.length());
            }
            at = seen.indexOf(real, last + 1);
        }
        if (!found) return null;

        String[] result = new String[parts.length];
        StringBuilder out = new StringBuilder();
        n = 0;
        for (int p = 0; p < parts.length; p++) {
            String part = parts[p];
            out.setLength(0);
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                if (c == '\u00a7') {
                    out.append(c);
                    if (++i < part.length()) out.append(part.charAt(i));
                } else {
                    String letter = letters[n++];
                    if (letter == null) out.append(c);
                    else out.append(letter);
                }
            }
            result[p] = out.toString();
        }
        return result;
    }

    private static boolean isNameChar(char c) {
        return c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }
}
