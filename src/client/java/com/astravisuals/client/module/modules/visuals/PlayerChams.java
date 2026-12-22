package com.astravisuals.client.module.modules.visuals;

/** The same materials on other players, only where you can already see them. */
public final class PlayerChams extends Chams {
    private static PlayerChams instance;

    public PlayerChams() {
        super("PlayerChams", "Liquid metal, fire, ocean or a glowing outline on other players and their armor");
        instance = this;
    }

    public static PlayerChams active() {
        return instance != null && instance.isEnabled() ? instance : null;
    }
}
