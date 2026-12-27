package com.ghostvisuals;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GhostMod implements ModInitializer {
    public static final String MOD_ID = "ghostvisuals";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        OldSettings.move();
        LOGGER.info("Ghost initialized");
    }
}
