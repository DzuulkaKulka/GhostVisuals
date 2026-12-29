package com.ghostvisuals.client.module.modules.player;

import com.ghostvisuals.client.gui.NameChangerScreen;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ActionSetting;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
            mc.gui.setScreen(new NameChangerScreen(mc.gui.screen()));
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
        return FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals").resolve("namechanger.txt");
    }

    private static String load() {
        try {
            String saved = Files.readString(file(), StandardCharsets.UTF_8).trim();
            if (saved.matches("[A-Za-z0-9_]{1,16}")) return saved;
        } catch (IOException ignored) {
        }
        return "Ghost";
    }

    public static void beginRaw() {
        raw++;
    }

    public static void endRaw() {
        raw--;
    }

    /** Changes with the shown nick, so text the game keeps ready-made knows when it is out of date. */
    public static int version() {
        NameChanger module = instance;
        return module == null || !module.isEnabled() ? 0 : module.nick.hashCode() | 1;
    }

    private static String real() {
        NameChanger module = instance;
        if (module == null || !module.isEnabled() || raw > 0) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) return null;
        String real = mc.getUser().getName();
        return real.isEmpty() || real.equals(module.nick) ? null : real;
    }

    /** {@code text} with your name swapped for the chosen one. Longer names that contain yours stay as they are. */
    public static String apply(String text) {
        if (text == null) return null;
        String real = real();
        if (real == null || text.length() < real.length()) return text;
        if (!text.contains(real) && text.indexOf('\u00a7') < 0) return text;
        String[] renamed = NameSwap.swap(new String[]{text}, real, instance.nick);
        return renamed == null ? text : renamed[0];
    }

    /** The same for text made of separately styled parts, where a gradient can cut the name into single letters. */
    public static FormattedText apply(FormattedText text) {
        String real = real();
        if (real == null) return text;
        String nick = instance.nick;
        return new FormattedText() {
            @Override
            public <T> Optional<T> visit(FormattedText.ContentConsumer<T> out) {
                return visit((style, part) -> out.accept(part), Style.EMPTY);
            }

            @Override
            public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> out, Style style) {
                List<String> parts = new ArrayList<>();
                List<Style> styles = new ArrayList<>();
                text.visit((partStyle, part) -> {
                    parts.add(part);
                    styles.add(partStyle);
                    return Optional.empty();
                }, style);
                String[] shown = parts.toArray(new String[0]);
                String[] renamed = NameSwap.swap(shown, real, nick);
                if (renamed != null) shown = renamed;
                for (int i = 0; i < shown.length; i++) {
                    Optional<T> stop = out.accept(styles.get(i), shown[i]);
                    if (stop.isPresent()) return stop;
                }
                return Optional.empty();
            }
        };
    }
}
