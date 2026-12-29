package com.ghostvisuals.client.module.setting;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Text that is only kept in the config and never shown as a row. */
public final class HiddenSetting extends Setting {
    private final Supplier<String> save;
    private final Consumer<String> load;

    public HiddenSetting(String name, Supplier<String> save, Consumer<String> load) {
        super(name);
        this.save = save;
        this.load = load;
        showWhen(() -> false);
    }

    public String save() {
        return save.get();
    }

    public void load(String text) {
        load.accept(text);
    }
}
