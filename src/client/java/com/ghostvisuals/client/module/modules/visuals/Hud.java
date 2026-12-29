package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.gui.HudEditorScreen;
import com.ghostvisuals.client.hud.HudManager;
import com.ghostvisuals.client.hud.Rows;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * On-screen overlay made of independent elements (watermark panel, FPS, coordinates, speed, keystrokes,
 * keybinds, module list and the island). Positions are edited in {@link HudEditorScreen}.
 */
public class Hud extends Module {
    private final BooleanSetting watermark = add(new BooleanSetting("Watermark", true));
    private final BooleanSetting fps = add(new BooleanSetting("FPS", true));
    private final BooleanSetting coords = add(new BooleanSetting("Coordinates", true));
    private final BooleanSetting speed = add(new BooleanSetting("Blocks per second", true));
    private final BooleanSetting keystrokes = add(new BooleanSetting("Keystrokes", false));
    private final BooleanSetting effects = add(new BooleanSetting("Potion Effects", false));
    private final BooleanSetting cooldowns = add(new BooleanSetting("Cooldowns", false));
    private final BooleanSetting moduleList = add(new BooleanSetting("Module list", true));
    private final BooleanSetting island = add(new BooleanSetting("Island", true));

    private final BooleanSetting lyrics = add(new BooleanSetting("Spotify Lyrics", true));
    private final BooleanSetting armor = add(new BooleanSetting("Armor HUD", true));
    private final BooleanSetting enemy = add(new BooleanSetting("Enemy HUD", true));
    private final BooleanSetting music = add(new BooleanSetting("Music", false));
    private final BooleanSetting scoreboard = add(new BooleanSetting("Scoreboard", false));
    private final BooleanSetting hotbar = add(new BooleanSetting("Hotbar", false));
    private final BooleanSetting inventory = add(new BooleanSetting("Inventory", false));
    private final BooleanSetting ping = add(new BooleanSetting("Ping", true));
    private final BooleanSetting notifications = add(new BooleanSetting("Notifications", false));
    private final BooleanSetting title = add(new BooleanSetting("Title", true));
    private final HudManager manager;

    public Hud() {
        super("HUD", "Movable on-screen elements and island", Category.VISUALS);
        manager = new HudManager(watermark, fps, coords, speed, keystrokes, effects, cooldowns, moduleList, island, lyrics, enemy, armor, music, scoreboard, hotbar, inventory, ping, notifications, title);

        HudElementRegistry.attachElementBefore(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("ghostvisuals", "enemy_body"), (ctx, delta) -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (!isEnabled() || mc.player == null || mc.gui.hud.isHidden()
                            || mc.gui.screen() instanceof HudEditorScreen) return;
                    manager.renderBody(ctx, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(),
                            delta.getRealtimeDeltaTicks() / 20f);
                });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("ghostvisuals", "hud"), this::onRender);
    }

    /** True while the HUD module is on (chat media buttons and the layout editor only make sense then). */
    public static boolean isActive() {
        Module m = com.ghostvisuals.client.module.ModuleManager.getInstance().getModules().stream()
                .filter(x -> x instanceof Hud).findFirst().orElse(null);
        return m != null && m.isEnabled();
    }

    @Override
    public void onTick() {
        Rows.Bps.tick(Minecraft.getInstance());
    }

    private void onRender(GuiGraphicsExtractor ctx, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;
        if (!isEnabled()) return;
        // the editor draws the HUD itself, and the pause menu has its own logo and clock in the same corners
        if (mc.gui.screen() instanceof HudEditorScreen
                || mc.gui.screen() instanceof com.ghostvisuals.client.gui.GhostPauseScreen) return;

        float dt = delta.getRealtimeDeltaTicks() / 20f;

        manager.render(ctx, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), dt, false, null);
    }
}
