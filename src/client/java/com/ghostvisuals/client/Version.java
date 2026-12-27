package com.ghostvisuals.client;

import net.fabricmc.loader.api.FabricLoader;

/** The mod version from fabric.mod.json (filled in from gradle.properties at build time). */
public final class Version {

    private static String cached;

    private Version() {}

    public static String get() {
        if (cached == null) {
            cached = FabricLoader.getInstance().getModContainer("ghostvisuals-client")
                    .map(c -> c.getMetadata().getVersion().getFriendlyString())
                    .orElse("dev");
        }
        return cached;
    }
}
