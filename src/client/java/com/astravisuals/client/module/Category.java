package com.astravisuals.client.module;

public enum Category {
    VISUALS("Visuals"),
    MOVEMENT("Movement"),
    PLAYER("Player");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
