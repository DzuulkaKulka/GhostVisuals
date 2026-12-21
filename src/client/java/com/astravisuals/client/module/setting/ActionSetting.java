package com.astravisuals.client.module.setting;

/** A button inside a module's settings that runs an action (for example opening an editor). */
public final class ActionSetting extends Setting {
    private final String label;
    private final Runnable action;

    public ActionSetting(String name, String label, Runnable action) {
        super(name);
        this.label = label;
        this.action = action;
    }

    public String label() {
        return label;
    }

    public void run() {
        action.run();
    }
}
