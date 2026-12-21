package com.astravisuals.client.gui;

import com.astravisuals.AstraMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Singleplayer: every world is a tile. */
public class GhostWorldsScreen extends GhostGridScreen {

    private CompletableFuture<List<LevelSummary>> loading;
    private final Map<String, FaviconTexture> icons = new HashMap<>();

    public GhostWorldsScreen(Screen parent) {
        super(parent, "Singleplayer");
    }

    @Override
    protected void init() {
        super.init();
        if (loading != null) return;
        try {
            LevelStorageSource source = Minecraft.getInstance().getLevelSource();
            loading = source.loadLevelSummaries(source.findLevelCandidates())
                    .thenApply(list -> list.stream().sorted().toList());
        } catch (Exception e) {
            AstraMod.LOGGER.warn("Could not list worlds", e);
            loading = CompletableFuture.failedFuture(e);
        }
    }

    @Override
    public void removed() {
        icons.values().forEach(icon -> {
            if (icon != null) icon.close();
        });
        icons.clear();
        loading = null;
        super.removed();
    }

    private List<LevelSummary> worlds() {
        if (loading == null || !loading.isDone() || loading.isCompletedExceptionally()) return List.of();
        return loading.join();
    }

    @Override
    protected String heading() {
        return tr("Jeden gracz", "Singleplayer");
    }

    @Override
    protected String summary() {
        if (loading != null && loading.isCompletedExceptionally()) {
            return tr("Nie udało się wczytać światów, użyj klasycznej listy", "Could not load worlds, use the classic list");
        }
        if (loading == null || !loading.isDone()) return tr("Wczytuję światy…", "Loading worlds…");
        return tr("Kliknij, żeby grać. Prawy przycisk: więcej", "Click to play. Right click for more");
    }

    private Identifier icon(LevelSummary world) {
        String id = world.getLevelId();
        if (!icons.containsKey(id)) {
            FaviconTexture texture = null;
            Path file = world.getIcon();
            if (file != null && Files.isRegularFile(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    NativeImage image = NativeImage.read(in);
                    texture = FaviconTexture.forWorld(Minecraft.getInstance().getTextureManager(), id);
                    texture.upload(image);
                } catch (Exception e) {
                    if (texture != null) texture.close();
                    texture = null;
                }
            }
            icons.put(id, texture);
        }
        FaviconTexture texture = icons.get(id);
        return texture == null ? null : texture.textureLocation();
    }

    @Override
    protected List<Tile> tiles() {
        Minecraft mc = Minecraft.getInstance();
        List<Tile> tiles = new ArrayList<>();
        tiles.add(new Tile("+", tr("Nowy świat", "New world"), "", null, -1, 0,
                () -> CreateWorldScreen.openFresh(mc, () -> mc.setScreenAndShow(this)), List.of()));
        SimpleDateFormat date = new SimpleDateFormat("d.MM");
        for (LevelSummary world : worlds()) {
            String id = world.getLevelId();
            String mode = world.isHardcore() ? "Hardcore" : world.getGameMode().getShortDisplayName().getString();
            String sub = world.isLocked() ? tr("Otwarty gdzie indziej", "In use")
                    : mode + " · " + date.format(new Date(world.getLastPlayed()));
            Runnable play = () -> {
                if (world.primaryActionActive()) mc.createWorldOpenFlows().openWorld(id, () -> mc.setScreenAndShow(this));
            };
            List<Action> actions = actions();
            if (world.primaryActionActive()) actions.add(new Action(tr("Graj", "Play"), false, play));
            if (world.canEdit()) actions.add(new Action(tr("Edytuj", "Edit"), false, () -> edit(id)));
            if (world.canDelete()) actions.add(new Action(tr("Usuń", "Delete"), true, () -> delete(world)));
            tiles.add(new Tile(id, world.getLevelName(), sub, icon(world), Msdf.GLOBE,
                    world.isDisabled() || !world.isCompatible() ? 0xFFB347 : 0, play, actions));
        }
        return tiles;
    }

    private void edit(String id) {
        Minecraft mc = Minecraft.getInstance();
        LevelStorageSource.LevelStorageAccess access = null;
        try {
            access = mc.getLevelSource().validateAndCreateAccess(id);
            LevelStorageSource.LevelStorageAccess open = access;
            mc.setScreenAndShow(EditWorldScreen.create(mc, open, changed -> {
                open.safeClose();
                mc.setScreenAndShow(this);
            }));
        } catch (Exception e) {
            AstraMod.LOGGER.warn("Could not edit world {}", id, e);
            if (access != null) access.safeClose();
            mc.setScreenAndShow(new SelectWorldScreen(this));
        }
    }

    private void delete(LevelSummary world) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreenAndShow(new ConfirmScreen(yes -> {
            if (yes) {
                try (LevelStorageSource.LevelStorageAccess access = mc.getLevelSource().createAccess(world.getLevelId())) {
                    access.deleteLevel();
                } catch (Exception e) {
                    AstraMod.LOGGER.warn("Could not delete world {}", world.getLevelId(), e);
                }
            }
            mc.setScreenAndShow(this);
        }, Component.translatable("selectWorld.deleteQuestion"),
                Component.translatable("selectWorld.deleteWarning", world.getLevelName()),
                Component.translatable("selectWorld.deleteButton"), CommonComponents.GUI_CANCEL));
    }

    @Override
    protected List<Button> buttons() {
        return List.of(new Button(tr("Klasyczna lista", "Classic list"),
                () -> Minecraft.getInstance().setScreenAndShow(new SelectWorldScreen(this))));
    }
}
