package com.astravisuals.client.hud;

import net.minecraft.world.entity.player.Player;

import java.util.List;

/** Lets world effects mark the same players the Enemy HUD shows. */
public final class EnemyTargets {
    private EnemyTargets() {}

    public static List<Player> get() {
        return EnemyHud.targets();
    }
}
