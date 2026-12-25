package com.astravisuals.compat;

public record KeyEvent(int key, int scancode, int modifiers) {
    public boolean isEscape() {
        return key == 256;
    }

    public boolean isConfirmation() {
        return key == 257 || key == 335;
    }

    public boolean hasControlDown() {
        return (modifiers & 2) != 0;
    }

    public boolean hasShiftDown() {
        return (modifiers & 1) != 0;
    }

    public boolean isPaste() {
        return key == 86 && hasControlDown() && !hasShiftDown();
    }

    public boolean isCopy() {
        return key == 67 && hasControlDown() && !hasShiftDown();
    }
}
