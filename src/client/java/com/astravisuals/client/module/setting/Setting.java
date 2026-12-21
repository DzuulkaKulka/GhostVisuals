package com.astravisuals.client.module.setting;

/** Base type for anything that can be tweaked from the module card in the GUI. */
public abstract class Setting {
    private final String name;

    private java.util.function.BooleanSupplier shown = () -> true;

    protected Setting(String name) {
        this.name = name;
    }

    /** Hide this row in the GUI unless the condition holds (the value is still saved). */
    @SuppressWarnings("unchecked")
    public final <T extends Setting> T showWhen(java.util.function.BooleanSupplier condition) {
        this.shown = condition;
        return (T) this;
    }

    public final boolean isShown() {
        return shown.getAsBoolean();
    }

    public final String getName() {
        return name;
    }
}
