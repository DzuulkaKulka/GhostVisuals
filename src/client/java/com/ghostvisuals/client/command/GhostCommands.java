package com.ghostvisuals.client.command;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.config.CloudConfigs;
import com.ghostvisuals.client.config.ConfigManager;
import com.ghostvisuals.client.gui.ClickGuiScreen;
import com.ghostvisuals.client.gui.HudEditorScreen;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.hud.BossBars;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.SafeMode;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.setting.Setting;
import com.ghostvisuals.client.online.GhostOnline;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Commands typed in the chat, such as ",ghostvisuals config load PvP". They stay on this computer:
 * the message is caught before it is sent, and only the player sees the answer.
 */
public final class GhostCommands {
    private static final String NAME = ",ghostvisuals", SHORT = ",gv", CATCH = ",ghost";
    private static final long CONFIRM_MS = 15_000L;
    private static final int WHITE = 0xFFFFFF, GRAY = 0xA8A8A8, RED = 0xFF7373;

    private static final String[][] HELP = {
            {"config list", "your configs"},
            {"config load <name>", "switch to a config"},
            {"config unload", "go back to Default"},
            {"config save", "save the config in use"},
            {"config create <name>", "new config from how it is now"},
            {"config delete <name>", "remove a config"},
            {"config share [name]", "copy a code for a friend"},
            {"config import <code>", "add a friend's config"},
            {"menu", "open the menu"},
            {"hud", "move the HUD"},
            {"look <solid|blur|glass>", "menu background"},
            {"color <name>", "accent color"},
            {"bar <bottom|top|left|right>", "category bar"},
            {"scale <70-130>", "menu size"},
            {"fog <0-100>", "fog of Ambience"},
            {"bossbar <on|off>", "server boss bars, only for you"},
            {"safemode <on|off>", "block the risky modules"},
            {"online <on|off>", "icons by nicks"}};

    private static final List<String> CONFIG = List.of("list", "load", "unload", "save", "create", "delete", "share", "import");
    private static final List<String> MAIN = List.of("help", "config", "menu", "hud", "look", "color", "bar", "scale", "fog", "bossbar", "safemode", "online");
    private static final List<String> NAMED = List.of("load", "delete", "share");
    private static final List<String> LOOKS = List.of("solid", "blur", "glass"), SIDES = List.of("bottom", "top", "left", "right"),
            SWITCH = List.of("on", "off");

    private static Supplier<Screen> next;
    private static String asked = "";
    private static long askedAt;

    private GhostCommands() {}

    public static void register() {
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!isCommand(message)) return true;
            try {
                run(message.trim());
            } catch (Exception e) {
                com.ghostvisuals.GhostMod.LOGGER.error("Command failed: {}", message, e);
                bad(Lang.t("That did not work, the details are in the game log"));
            }
            return false;
        });
    }

    /** Opens the screen a command asked for, once the chat has closed. */
    public static void tick(Minecraft mc) {
        if (next == null) return;
        Supplier<Screen> screen = next;
        next = null;
        if (mc.player != null) mc.gui.setScreen(screen.get());
    }

    /** Anything that starts like our command, so a typo does not end up in the public chat. */
    public static boolean isCommand(String message) {
        String first = message.trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        return first.equals(SHORT) || first.startsWith(CATCH);
    }

    private static void run(String line) {
        String[] words = line.split("\\s+", 3);
        String first = words[0].toLowerCase(Locale.ROOT);
        if (!first.equals(SHORT) && !first.equals(NAME)) {
            bad(Lang.t("Unknown command. Did you mean ") + NAME + "?");
            return;
        }
        String what = words.length > 1 ? words[1].toLowerCase(Locale.ROOT) : "help";
        String rest = words.length > 2 ? words[2].trim() : "";
        switch (what) {
            case "help" -> help();
            case "config", "configs" -> config(rest);
            case "menu" -> next = ClickGuiScreen::new;
            case "hud" -> next = () -> new HudEditorScreen(null);
            case "look" -> pick("look", LOOKS, rest, i -> {
                Theme.setBackground(i);
                changed(Lang.t("Menu background: ") + Lang.t(LOOKS.get(i)));
            });
            case "bar" -> pick("bar", SIDES, rest, i -> {
                Theme.setBar(i);
                changed(Lang.t("Category bar: ") + Lang.t(SIDES.get(i)));
            });
            case "color" -> pick("color", colors(), rest, i -> {
                Theme.setPreset(Theme.PRESETS[i]);
                changed(Lang.t("Accent color: ") + Lang.t(Theme.PRESETS[i].name()));
            });
            case "scale" -> number("scale", rest, 70, 130, v -> {
                Theme.setGuiScale(v / 100f);
                changed(Lang.t("Menu size: ") + v + "%");
            });
            case "fog" -> number("fog", rest, 0, 100, GhostCommands::fog);
            case "bossbar" -> pick("bossbar", SWITCH, rest, i -> bossBars(i == 0));
            case "safemode" -> pick("safemode", SWITCH, rest, i -> safeMode(i == 0));
            case "online" -> pick("online", SWITCH, rest, i -> {
                GhostOnline.set(i == 0);
                good(Lang.t("GhostVisuals online is ") + Lang.t(SWITCH.get(i)));
            });
            default -> bad(Lang.t("There is no \"") + what + Lang.t("\". Type ") + SHORT + " help");
        }
    }

    private static void help() {
        good(Lang.t("Commands, only you see them. ") + SHORT + Lang.t(" works too:"));
        for (String[] h : HELP) say(Component.literal("  " + SHORT + " " + h[0]).withColor(WHITE)
                .append(Component.literal("  " + Lang.t(h[1])).withColor(GRAY)));
    }

    // ── configs ──

    private static void config(String rest) {
        String[] words = rest.split("\\s+", 2);
        String what = words[0].toLowerCase(Locale.ROOT), name = words.length > 1 ? words[1].trim() : "";
        switch (what) {
            case "", "list" -> {
                good(Lang.t("Your configs:"));
                for (String c : ConfigManager.list()) {
                    boolean used = c.equals(ConfigManager.current());
                    say(Component.literal("  " + label(c)).withColor(used ? Theme.highlight() & 0xFFFFFF : WHITE)
                            .append(Component.literal(used ? Lang.t("  in use") + (ConfigManager.isDirty() ? Lang.t(", not saved") : "") : "").withColor(GRAY)));
                }
            }
            case "load" -> existing("load", name, GhostCommands::load);
            case "unload" -> {
                if (ConfigManager.current().equals(ConfigManager.list().get(0))) bad(Lang.t("No config is loaded, you are on Default"));
                else load(ConfigManager.list().get(0));
            }
            case "save" -> {
                if (ConfigManager.save()) good(Lang.t("Saved ") + label(ConfigManager.current()));
                else bad(Lang.t("Could not save, the details are in the game log"));
            }
            case "create" -> {
                String clean = ConfigManager.sanitize(name);
                if (clean.isEmpty()) bad(name.isEmpty() ? Lang.t("Add a name: ") + SHORT + " config create <name>" : Lang.t("This name does not work, use letters and digits"));
                else if (find(clean) != null) bad(find(clean) + Lang.t(" already exists"));
                else {
                    String made = ConfigManager.create(clean);
                    if (made == null) bad(Lang.t("Could not create it, the details are in the game log"));
                    else good(Lang.t("Created ") + made + Lang.t(". You are using it now"));
                }
            }
            case "delete" -> existing("delete", name, found -> {
                if (found.equals(ConfigManager.list().get(0))) bad(Lang.t("Default always stays"));
                else if (sure("delete " + found, Lang.t("Delete ") + found + Lang.t(" for good?"))) {
                    if (ConfigManager.delete(found)) good(Lang.t("Deleted ") + found);
                    else bad(Lang.t("Could not delete ") + found);
                }
            });
            case "share" -> {
                if (name.isEmpty()) share(ConfigManager.current());
                else existing("share", name, GhostCommands::share);
            }
            case "import" -> {
                if (CloudConfigs.cleanCode(name).length() != 8) bad(Lang.t("Add the 8-character code: ") + SHORT + " config import <code>");
                else CloudConfigs.load(name, "Cloud", r -> Minecraft.getInstance().execute(() -> {
                    String added = r.error() ? null : ConfigManager.importText("Cloud " + r.code(), r.message());
                    if (r.error()) bad(r.message());
                    else if (added == null) bad(Lang.t("That code is not a GhostVisuals config"));
                    else if (added.equals(ConfigManager.current())) good(Lang.t("Added ") + added + Lang.t(". You are using it now"));
                    else good(Lang.t("Added ") + added + Lang.t(". To use it: ") + SHORT + " config load " + added);
                }));
            }
            default -> bad(Lang.t("Use ") + SHORT + " config " + String.join(", ", CONFIG));
        }
    }

    private static void load(String name) {
        if (name.equals(ConfigManager.current())) {
            bad(Lang.t("You are already using ") + label(name));
            return;
        }
        if (!ConfigManager.isAutoSave() && ConfigManager.isDirty()
                && !sure("load " + name, label(ConfigManager.current()) + Lang.t(" has changes you did not save, they will be lost."))) return;
        if (ConfigManager.load(name)) good(Lang.t("Loaded ") + label(name));
        else bad(Lang.t("Could not load ") + label(name));
    }

    private static void share(String name) {
        if (name.equals(ConfigManager.current()) && ConfigManager.isDirty()) ConfigManager.save();
        CloudConfigs.share(name, r -> Minecraft.getInstance().execute(() -> {
            if (r.error()) {
                bad(r.message());
                return;
            }
            Minecraft.getInstance().keyboardHandler.setClipboard(r.code());
            good(Lang.t("Code ") + r.code() + Lang.t(" for ") + label(name) + Lang.t(" is copied. Send it to a friend"));
        }));
    }

    private static void existing(String what, String name, Consumer<String> action) {
        String found = find(name);
        if (found != null) action.accept(found);
        else if (name.isEmpty()) bad(Lang.t("Add a name: ") + SHORT + " config " + what + " <name>");
        else bad(Lang.t("There is no config \"") + name + Lang.t("\". See ") + SHORT + " config list");
    }

    private static String find(String name) {
        for (String c : ConfigManager.list()) if (c.equalsIgnoreCase(name)) return c;
        return null;
    }

    private static String label(String name) {
        return name.equals(ConfigManager.list().get(0)) ? "Default" : name;
    }

    // ── settings ──

    private static void safeMode(boolean on) {
        if (on) {
            SafeMode.turnOn();
            good(Lang.t("Safe Mode is on, risky modules are blocked"));
        } else if (!SafeMode.isOn()) good(Lang.t("Safe Mode is already off"));
        else if (SafeMode.wasEverOff() || sure("safemode", Lang.t("Some servers ban for the risky modules."))) {
            SafeMode.turnOff();
            good(Lang.t("Safe Mode is off"));
        }
    }

    private static void bossBars(boolean on) {
        Theme.setBossBars(on);
        if (!on) changed(Lang.t("Server boss bars are hidden, only for you"));
        else changed(Lang.t("Server boss bars are visible")
                + (BossBars.mode == BossBars.HIDE_BARS ? Lang.t(". The island still hides them, change Bossbar in its settings") : ""));
    }

    private static void fog(int percent) {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (!module.getName().equals("Ambience")) continue;
            for (Setting setting : module.getSettings()) {
                if (setting instanceof NumberSetting n && n.getName().equals("Fog amount")) {
                    n.set(percent);
                    changed(Lang.t("Fog: ") + percent + "%" + (module.isEnabled() ? "" : Lang.t(". You will see it once Ambience is on")));
                }
            }
        }
    }

    private static List<String> colors() {
        List<String> names = new ArrayList<>();
        for (Theme.Preset p : Theme.PRESETS) names.add(p.name().toLowerCase(Locale.ROOT));
        return names;
    }

    private static void pick(String what, List<String> choices, String said, Consumer<Integer> action) {
        int i = choices.indexOf(said.toLowerCase(Locale.ROOT));
        if (i < 0) bad(Lang.t("Use ") + SHORT + " " + what + " " + String.join(", ", choices));
        else action.accept(i);
    }

    private static void number(String what, String said, int min, int max, Consumer<Integer> action) {
        String digits = said.replace("%", "").trim();
        int v = digits.matches("\\d{1,4}") ? Integer.parseInt(digits) : -1;
        if (v < min || v > max) bad(Lang.t("Use ") + SHORT + " " + what + Lang.t(" with a number from ") + min + Lang.t(" to ") + max);
        else action.accept(v);
    }

    // ── answers ──

    /** True when the same command is typed a second time soon after the question. */
    private static boolean sure(String key, String question) {
        long now = System.currentTimeMillis();
        if (key.equals(asked) && now - askedAt < CONFIRM_MS) {
            asked = "";
            return true;
        }
        asked = key;
        askedAt = now;
        bad(question + Lang.t(" Type it again to confirm"));
        return false;
    }

    private static void changed(String text) {
        if (ConfigManager.isAutoSave()) ConfigManager.save();
        good(text);
    }

    private static void good(String text) {
        answer(text, WHITE);
    }

    private static void bad(String text) {
        answer(text, RED);
    }

    private static void answer(String text, int color) {
        say(Component.literal("GhostVisuals » ").withColor(Theme.highlight() & 0xFFFFFF).append(Component.literal(text).withColor(color)));
    }

    private static void say(Component line) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
//#if 26.2
        mc.player.sendSystemMessage(line);
//#else
//$         mc.player.displayClientMessage(line, false);
//#endif
    }

    // ── hints while typing ──

    /** What can come next, and where in the line it starts. */
    public record Hints(int from, List<String> words) {}

    public static Hints hints(String line) {
        String low = line.toLowerCase(Locale.ROOT);
        int space = line.indexOf(' ');
        if (space < 0) {
            return matching(0, low, low.equals(SHORT) ? List.of(SHORT) : List.of(NAME));
        }
        String first = low.substring(0, space);
        if (!first.equals(NAME) && !first.equals(SHORT)) return null;
        int second = line.indexOf(' ', space + 1);
        if (second < 0) {
            return matching(space + 1, low.substring(space + 1), MAIN);
        }
        String what = low.substring(space + 1, second), rest = low.substring(second + 1);
        switch (what) {
            case "look": return matching(second + 1, rest, LOOKS);
            case "bar": return matching(second + 1, rest, SIDES);
            case "color": return matching(second + 1, rest, colors());
            case "bossbar", "safemode", "online": return matching(second + 1, rest, SWITCH);
            case "scale": return matching(second + 1, rest, List.of("70", "80", "90", "100", "110", "120", "130"));
            case "fog": return matching(second + 1, rest, List.of("0", "25", "50", "75", "100"));
            case "config", "configs": break;
            default: return null;
        }
        int third = rest.indexOf(' ');
        if (third < 0) return matching(second + 1, rest, CONFIG);
        String action = rest.substring(0, third);
        if (!NAMED.contains(action)) return null;
        List<String> names = ConfigManager.list();
        return matching(second + third + 2, rest.substring(third + 1), action.equals("delete") ? names.subList(1, names.size()) : names);
    }

    /** True when the line ends with a finished word that takes something after it, so Tab can move on. */
    public static boolean wantsMore(String line) {
        String[] words = line.toLowerCase(Locale.ROOT).split(" ", -1);
        String last = words[words.length - 1];
        return switch (words.length) {
            case 1 -> last.equals(NAME) || last.equals(SHORT);
            case 2 -> wantsMore(words[0]) && MAIN.contains(last) && !List.of("help", "menu", "hud").contains(last);
            case 3 -> wantsMore(words[0]) && words[1].equals("config") && (NAMED.contains(last) || last.equals("create") || last.equals("import"));
            default -> false;
        };
    }

    private static Hints matching(int from, String typed, List<String> all) {
        List<String> out = new ArrayList<>();
        for (String word : all) if (word.toLowerCase(Locale.ROOT).startsWith(typed)) out.add(word);
        return out.isEmpty() ? null : new Hints(from, out);
    }
}
