package com.ghostvisuals.client.module.setting;

public class ModeSetting extends Setting {
    private final String[] options;
    private int index;
    /** Option numbers in the order the list shows them, or null for the plain order. */
    private int[] order;
    private int line = -1;

    public ModeSetting(String name, String[] options, int defaultIndex) {
        super(name);
        this.options = options;
        this.index = Math.max(0, Math.min(options.length - 1, defaultIndex));
    }

    /** The order in the list. Configs keep the option's number, so the array itself must never be rearranged. */
    public ModeSetting listed(String... names) {
        if (names.length != options.length) throw new IllegalArgumentException(getName() + ": the list needs every option");
        int[] rows = new int[names.length];
        java.util.List<String> all = java.util.Arrays.asList(options);
        for (int i = 0; i < rows.length; i++) {
            rows[i] = all.indexOf(names[i]);
            if (rows[i] < 0) throw new IllegalArgumentException(getName() + ": no option " + names[i]);
        }
        order = rows;
        return this;
    }

    /** A thin line in the list above this row. */
    public ModeSetting lineAbove(int row) {
        line = row;
        return this;
    }

    public boolean hasLineAbove(int row) {
        return row == line;
    }

    /** The option shown in this row of the list. */
    public int inRow(int row) {
        return order == null ? row : order[row];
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
        int row = 0;
        while (row < size - 1 && inRow(row) != getIndex()) row++;
        setIndex(inRow(Math.floorMod(row + direction, size)));
    }
}
