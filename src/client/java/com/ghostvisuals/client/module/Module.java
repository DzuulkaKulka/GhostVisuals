package com.ghostvisuals.client.module;

import com.ghostvisuals.client.module.setting.Setting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting> settings = new ArrayList<>();
    private boolean enabled;
    private int key = GLFW.GLFW_KEY_UNKNOWN;

    protected Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public String getName() {
        return name;
    }

    /** The name on screen; {@link #getName()} is the one in saved configs. */
    public String getTitle() {
        return name;
    }

    /** Whether the module has its own tile in the menu; the others have their own place, such as the Cosmetics page. */
    public boolean isListed() {
        return true;
    }

    public String getDescription() {
        return description;
    }

    /** Credit line for third-party work, shown at the bottom of the settings window; empty when there is none. */
    public String getCredit() {
        return "";
    }

    public Category getCategory() {
        return category;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getKey() {
        return key;
    }

    public void setKey(int key) {
        this.key = key;
    }

    public String getKeyName() {
        if (key == GLFW.GLFW_KEY_UNKNOWN || key == 0) return "NONE";
        String name = GLFW.glfwGetKeyName(key, 0);
        if (name != null && !name.isEmpty()) return name.toUpperCase(Locale.ROOT);
        return switch (key) {
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            default -> "K" + key;
        };
    }

    public List<Setting> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    /** How the module key works: press to flip, or active only while held. */
    public enum BindMode { TOGGLE, HOLD }

    private BindMode bindMode = BindMode.TOGGLE;

    public BindMode getBindMode() {
        return bindMode;
    }

    public void setBindMode(BindMode mode) {
        this.bindMode = mode;
    }

    public boolean hasSettings() {
        return !settings.isEmpty();
    }

    /** Registers a setting and returns it, so modules can read values from a field. */
    protected <S extends Setting> S add(S setting) {
        settings.add(setting);
        return setting;
    }

    /** Whether a config may switch this module back on. */
    public boolean isSaved() {
        return true;
    }

    /** Risky modules (for example automation) cannot be enabled while safe mode is on. */
    public boolean isRisky() {
        return false;
    }

    /** Held-for-a-moment helpers: no notification, no toggle sound and no entry in the module list. */
    public boolean isQuiet() {
        return false;
    }

    public void toggle() {
        if (!enabled && isRisky() && SafeMode.isOn()) {
            com.ghostvisuals.client.hud.Notifications.blocked(name);
            return;
        }
        enabled = !enabled;
        if (enabled && isRisky()) SafeMode.record(this);
        if (!isQuiet()) {
            com.ghostvisuals.client.hud.Notifications.module(this, enabled);
            com.ghostvisuals.client.hud.ToggleSound.play(enabled);
        }
        if (enabled) {
            onEnable();
        } else {
            onDisable();
        }
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled != enabled) {
            toggle();
        }
    }

    /** For modules that start switched on: no toast, sound or onEnable. */
    protected void enableSilently() {
        enabled = true;
    }

    protected void onEnable() {}

    protected void onDisable() {}

    public void onTick() {}
}
