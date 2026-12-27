package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;

/** The concrete label/value rows. */
public final class Rows {

    private Rows() {}

    public static final class Fps extends RowElement {
        public Fps(BooleanSetting vis) {
            super("fps", "FPS", vis, H.LEFT, V.TOP, 6f, 40f, "watermark");
        }

        @Override
        protected String label(Minecraft mc, boolean editor) {
            return "FPS";
        }

        @Override
        protected String value(Minecraft mc, boolean editor) {
            return String.valueOf(mc.getFps());
        }
    }

    public static final class Xyz extends RowElement {
        private final NumberSetting decimals = option(new NumberSetting("Decimals", 0f, 0f, 3f, 1f));

        public Xyz(BooleanSetting vis) {
            super("xyz", "Coordinates", vis, H.LEFT, V.TOP, 6f, 54f, "watermark");
        }

        @Override
        protected String label(Minecraft mc, boolean editor) {
            return "XYZ";
        }

        @Override
        protected String value(Minecraft mc, boolean editor) {
            if (mc.player == null) return "0.0  0.0  0.0";
            String f = "%." + (int) decimals.get() + "f";
            return String.format(f + " " + f + " " + f, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        }
    }

    /** Latency to the server as the player list reports it. */
    public static final class Ping extends RowElement {
        public Ping(BooleanSetting vis) {
            super("ping", "Ping", vis, H.LEFT, V.TOP, 6f, 96f, "watermark");
        }

        @Override
        protected String label(Minecraft mc, boolean editor) {
            return "Ping";
        }

        @Override
        protected String value(Minecraft mc, boolean editor) {
            var connection = mc.getConnection();
            var info = connection == null || mc.player == null ? null : connection.getPlayerInfo(mc.player.getUUID());
            return info == null ? "-" : Math.max(0, info.getLatency()) + " ms";
        }
    }

    /** Horizontal speed in blocks per second. */
    public static final class Bps extends RowElement {
        private final ModeSetting unit = option(new ModeSetting("Unit", new String[]{"blocks/s", "km/h"}, 0));
        private static double lastX;
        private static double lastZ;
        private static boolean haveLast;
        private static float bps;

        public static float currentBps() {
            return bps;
        }

        public Bps(BooleanSetting vis) {
            super("bps", "Speed", vis, H.LEFT, V.TOP, 6f, 82f, "watermark");
        }

        /** Call once per client tick. */
        public static void tick(Minecraft mc) {
            if (mc.player == null) {
                haveLast = false;
                bps = 0f;
                return;
            }
            double x = mc.player.getX();
            double z = mc.player.getZ();
            if (haveLast) {
                double dist = Math.hypot(x - lastX, z - lastZ);
                bps = bps * 0.7f + (float) (dist * 20.0) * 0.3f;
            }
            lastX = x;
            lastZ = z;
            haveLast = true;
        }

        @Override
        protected String label(Minecraft mc, boolean editor) {
            return unit.getIndex() == 0 ? Lang.t("Blocks/s") : Lang.t("Speed");
        }

        @Override
        protected String value(Minecraft mc, boolean editor) {
            return unit.getIndex() == 0 ? String.format("%.1f", bps) : String.format("%.1f km/h", bps * 3.6f);
        }
    }
}
