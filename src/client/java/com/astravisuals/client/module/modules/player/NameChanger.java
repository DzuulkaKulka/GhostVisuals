package com.astravisuals.client.module.modules.player;

import com.astravisuals.client.gui.NameChangerScreen;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.ActionSetting;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Shows another name in place of yours wherever this game draws text. Only you see it. */
public class NameChanger extends Module {

    private static NameChanger instance;
    /** Above zero while the game measures positions inside a string it will later cut up. */
    private static int raw;

    private String nick = load();

    public NameChanger() {
        super("Name Changer", "Shows a different nick for you, only on your screen", Category.PLAYER);
        instance = this;
        add(new ActionSetting("Nick", "Change", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreenAndShow(new NameChangerScreen(mc.gui.screen()));
        }));
    }

    public static String nick() {
        return instance == null ? "" : instance.nick;
    }

    public static void setNick(String value) {
        if (instance == null || !value.matches("[A-Za-z0-9_]{1,16}")) return;
        instance.nick = value;
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), value, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("astravisuals").resolve("namechanger.txt");
    }

    private static String load() {
        try {
            String saved = Files.readString(file(), StandardCharsets.UTF_8).trim();
            if (saved.matches("[A-Za-z0-9_]{1,16}")) return saved;
        } catch (IOException ignored) {
        }
        return "Astra";
    }

    public static void beginRaw() {
        raw++;
    }

    public static void endRaw() {
        raw--;
    }

    /** {@code text} with your name swapped for the chosen one. Longer names that contain yours stay as they are. */
    public static String apply(String text) {
        NameChanger module = instance;
        if (module == null || !module.isEnabled() || raw > 0 || text == null) return text;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) return text;
        String real = mc.getUser().getName();
        int at = text.indexOf(real);
        if (at < 0 || real.isEmpty()) return text;
        StringBuilder out = new StringBuilder(text.length());
        int from = 0;
        while (at >= 0) {
            int end = at + real.length();
            // "\u00a7a" is a colour code, so its letter does not count as part of the name.
            boolean startsWord = at == 0 || !isNameChar(text.charAt(at - 1))
                    || (at >= 2 && text.charAt(at - 2) == '\u00a7');
            boolean endsWord = end == text.length() || !isNameChar(text.charAt(end));
            out.append(text, from, at).append(startsWord && endsWord ? module.nick : real);
            from = end;
            at = text.indexOf(real, end);
        }
        return out.append(text, from, text.length()).toString();
    }

    private static boolean isNameChar(char c) {
        return c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }

    /** The same text with the name swapped, for code that has to lay lines out before drawing them. */
    public static FormattedText apply(FormattedText text) {
        if (instance == null || !instance.isEnabled()) return text;
        return new FormattedText() {
            @Override
            public <T> Optional<T> visit(FormattedText.ContentConsumer<T> out) {
                return text.visit(part -> out.accept(NameChanger.apply(part)));
            }

            @Override
            public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> out, Style style) {
                return text.visit((partStyle, part) -> out.accept(partStyle, NameChanger.apply(part)), style);
            }
        };
    }
}
