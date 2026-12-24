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
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** Singleplayer: every world is a tile. */
public class GhostWorldsScreen extends GhostGridScreen {

    private CompletableFuture<List<LevelSummary>> loading;
    private final Map<String, FaviconTexture> icons = new HashMap<>();
    /** Sizes on disk, counted when a world is first looked at; -1 while counting. */
    private final Map<String, Long> sizes = new ConcurrentHashMap<>();
    private List<Tile> ready;
    private long readyAt;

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
        sizes.clear();
        ready = null;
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
        List<LevelSummary> worlds = worlds();
        int n = worlds.size();
        if (n == 0) return tr("Stwórz pierwszy świat kafelkiem z plusem", "Create your first world with the plus tile");
        long latest = 0L;
        for (LevelSummary world : worlds) latest = Math.max(latest, world.getLastPlayed());
        return (polish ? n + " " + MenuText.count(n, "świat", "światy", "światów") : n + (n == 1 ? " world" : " worlds"))
                + (latest > 0 ? tr("  ·  ostatnia gra ", "  ·  last played ") + MenuText.ago(latest) : "");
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
    protected List<Sort> sorts() {
        return List.of(new Sort(tr("Ostatnio grane", "Last played"), null),
                new Sort(tr("Nazwa", "Name"), Comparator.comparing(Tile::name, String.CASE_INSENSITIVE_ORDER)));
    }

    @Override
    protected void refresh() {
        removed();
        init();
    }

    @Override
    protected void resting(String key) {
        if (key.equals("+") || sizes.putIfAbsent(key, -1L) != null) return;
        Path folder = Minecraft.getInstance().getLevelSource().getLevelPath(key);
        CompletableFuture.runAsync(() -> {
            long total = 0L;
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : (Iterable<Path>) files::iterator) if (Files.isRegularFile(file)) total += Files.size(file);
                sizes.put(key, total);
            } catch (Exception e) {
                sizes.put(key, -2L);
            }
            readyAt = 0L;
        }, Util.ioPool());
    }

    private static String size(long bytes) {
        return bytes >= 1L << 30 ? String.format(java.util.Locale.ROOT, "%.1f GB", bytes / (double) (1L << 30))
                : Math.max(1, bytes >> 20) + " MB";
    }

    @Override
    protected List<Tile> tiles() {
        // worlds do not change by themselves, so the words are only written once a second
        long now = System.currentTimeMillis();
        if (ready == null || now - readyAt > 1000L) {
            ready = build();
            readyAt = worlds().isEmpty() ? 0L : now;
        }
        return ready;
    }

    private List<Tile> build() {
        Minecraft mc = Minecraft.getInstance();
        List<Tile> tiles = new ArrayList<>();
        tiles.add(new Tile("+", tr("Nowy świat", "New world"), "", null, -1, 0,
                () -> CreateWorldScreen.openFresh(mc, () -> mc.setScreenAndShow(this)), List.of(), Info.NONE));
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
            if (world.primaryActionActive()) actions.add(new Action(tr("Graj", "Play"), Msdf.PLAY, false, play));
            if (world.canEdit()) actions.add(new Action(tr("Edytuj", "Edit"), -1, false, () -> edit(id)));
            actions.add(new Action(tr("Otwórz folder", "Open folder"), Msdf.FOLDER, false,
                    () -> Util.getPlatform().openPath(mc.getLevelSource().getLevelPath(id))));
            if (world.canDelete()) actions.add(new Action(tr("Usuń", "Delete"), Msdf.TRASH, true, () -> delete(world)));
            tiles.add(new Tile(id, world.getLevelName(), sub, icon(world), Msdf.GLOBE,
                    world.isDisabled() || !world.isCompatible() ? 0xFFB347 : 0, play, actions, info(world, mode)));
        }
        return tiles;
    }

    private Info info(LevelSummary world, String mode) {
        String id = world.getLevelId(), version = world.getWorldVersionName().getString();
        String played = world.getLastPlayed() > 0 ? MenuText.ago(world.getLastPlayed()) : "";
        boolean cheats = !world.isLocked() && world.hasCommands();
        String line = world.isLocked() ? tr("Otwarty gdzie indziej", "Open somewhere else")
                : mode + (cheats ? tr("  ·  kody", "  ·  cheats") : "") + (version.isBlank() ? "" : "  ·  " + version);
        List<String[]> facts = new ArrayList<>();
        facts.add(new String[]{tr("Tryb", "Mode"), mode + (cheats ? tr(", kody", ", cheats") : "")});
        if (!played.isEmpty()) facts.add(new String[]{tr("Ostatnio", "Last played"), played});
        if (!version.isBlank()) facts.add(new String[]{tr("Wersja", "Version"), version});
        facts.add(new String[]{"Folder", id});
        long size = sizes.getOrDefault(id, -1L);
        if (size != -2L) facts.add(new String[]{tr("Rozmiar", "Size"), size < 0 ? tr("liczę...", "counting...") : size(size)});
        return new Info("w:" + id, id + " " + line, null, line, -1, 0, -2, false, played, facts, List.of());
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
