package com.ghostvisuals.client.module.setting;

public class ModeSetting extends Setting {
    private final String[] options;
    private int index;

    public ModeSetting(String name, String[] options, int defaultIndex) {
        super(name);
        this.options = options;
        this.index = Math.max(0, Math.min(options.length - 1, defaultIndex));
    }

    public int count() {
        return options.length;
    }

    public String optionAt(int i) {
        return options[Math.max(0, Math.min(options.length - 1, i))];
    }

    public String get() {
        return options[index];
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = Math.max(0, Math.min(options.length - 1, index));
    }

    public void cycle(int direction) {
        int size = options.length;
        setIndex(((getIndex() + direction) % size + size) % size);
    }
}
