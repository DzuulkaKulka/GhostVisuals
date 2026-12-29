package com.ghostvisuals.client.module;

import com.ghostvisuals.client.module.modules.player.NameChanger;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;
import java.util.Optional;
import java.util.regex.Pattern;

public final class SmartChat extends Module {
    private static SmartChat instance;
    private final BooleanSetting merge = add(new BooleanSetting("Group repeats", true));
    private final BooleanSetting mentions = add(new BooleanSetting("Highlight mentions", true));
    private final BooleanSetting copy = add(new BooleanSetting("Copy button", true));
    private int previous, previousNick;

    public SmartChat() {
        super("Smart Chat", "Groups repeats, highlights your nick and adds a [+] copy button", Category.PLAYER);
        instance = this;
    }

    public static SmartChat active() {
        return instance != null && instance.isEnabled() ? instance : null;
    }

    public boolean group() { return merge.get(); }

    static void refresh() {
        SmartChat s = instance;
        if (s == null) return;
        int state = !s.isEnabled() ? 0 : 8 + (s.merge.get()?1:0) + (s.copy.get()?2:0) + (s.mentions.get()?4:0);
        int nick = NameChanger.version(); // lines already on the chat are cut with the old name in them
        if (state == s.previous && nick == s.previousNick) return;
        s.previous = state;
        s.previousNick = nick;
        var mc = Minecraft.getInstance();
        //#if 26.2
        mc.gui.hud.getChat().rescaleChat();
        //#else
        //$ mc.gui.getChat().rescaleChat();
        //#endif
    }

    /** Your own message ("[VIP] Nick: hello"), not somebody calling you. */
    private static boolean sender(String text, int start, int end) {
        while (end < text.length() && " ])".indexOf(text.charAt(end)) >= 0) end++;
        if (end >= text.length() || ":>\u00bb\u203a\u2192|".indexOf(text.charAt(end)) < 0) return false;
        for (int i = 0; i < start; i++) if (":>\u00bb\u203a\u2192".indexOf(text.charAt(i)) >= 0) return false;
        return true;
    }

    /**
     * The text exactly as it is drawn. getString() is longer when a line holds a player head
     * ("[Nick head]" for one picture), which would move every highlight away from the nick.
     */
    private static String shown(Component line) {
        StringBuilder out = new StringBuilder();
        line.visit((style, part) -> {
            out.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        return out.toString();
    }

    public Component decorate(Component original, int count) {
        String text = shown(original);
        if (text.isBlank()) return original;
        MutableComponent result = Component.empty();
        String real = Minecraft.getInstance().getUser().getName();
        String alias = NameChanger.apply(real);
        if (mentions.get() && !real.isBlank()) {
            String names = Pattern.quote(real);
            if (!alias.isBlank() && !alias.equalsIgnoreCase(real)) names += "|" + Pattern.quote(alias);
            var match = Pattern.compile("(?:(?<![a-zA-Z0-9_])|(?<=\u00a7.))(?:" + names + ")(?![a-zA-Z0-9_])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text);
            boolean[] marked = new boolean[text.length()];
            boolean found = false;
            while (match.find()) {
                if (sender(text, match.start(), match.end())) continue;
                java.util.Arrays.fill(marked, match.start(), match.end(), true);
                found = true;
            }
            if (found) {
                int[] offset = {0};
                original.visit((style, part) -> {
                    for (int i = 0; i < part.length();) {
                        int j = i + 1;
                        boolean highlight = marked[offset[0] + i];
                        while (j < part.length() && marked[offset[0] + j] == highlight) j++;
                        result.append(Component.literal(part.substring(i, j))
                                .setStyle(highlight ? style.withColor(0xFFD35C) : style));
                        i = j;
                    }
                    offset[0] += part.length();
                    return Optional.empty();
                }, Style.EMPTY);
            } else result.append(original);
        } else result.append(original);
        if (count > 1) result.append(Component.literal(" \u00d7" + count).withStyle(s -> s.withColor(0x80DFCE)));
        if (copy.get()) {
            String value = NameChanger.apply(text.replaceAll("[\\uFFFC\\uE000-\\uF8FF]+ ?", "").strip());
            //#if 1.21.4
            //$ ClickEvent click = new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, value);
            //#else
            ClickEvent click = new ClickEvent.CopyToClipboard(value);
            //#endif
            result.append(Component.literal(" [+]").withStyle(s -> s.withColor(0x99B9DF).withClickEvent(click)));
        }
        return result;
    }
}
