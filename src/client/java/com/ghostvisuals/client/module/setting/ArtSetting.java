package com.ghostvisuals.client.module.setting;

import com.ghostvisuals.client.crosshair.CrosshairArt;

/** A small pixel drawing. It has an editor of its own, so it gets no row among the settings. */
public final class ArtSetting extends Setting {
    private int[] art;
    private int changes;

    public ArtSetting(String name, int[] art) {
        super(name);
        this.art = art;
        showWhen(() -> false);
    }

    /** Not a copy: use {@link #set} to change it. */
    public int[] get() {
        return art;
    }

    public void set(int[] value) {
        art = value;
        changes++;
    }

    /** Goes up with every change, for things worked out from the drawing. */
    public int changes() {
        return changes;
    }

    public String save() {
        return CrosshairArt.write(art);
    }

    public void load(String text) {
        int[] read = CrosshairArt.read(text);
        if (read != null) set(read);
    }
}
