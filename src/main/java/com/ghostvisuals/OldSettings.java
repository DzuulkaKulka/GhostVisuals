package com.ghostvisuals;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Settings and keys of versions before 1.14.2 were kept under another id. They are moved once, before the game
 * reads its options, so nobody loses configs, skins, fonts or key binds. This is the only place that knows that id.
 */
final class OldSettings {
    private static final String OLD = "astravisuals", NEW = "ghostvisuals";

    private OldSettings() {
    }

    static void move() {
        FabricLoader loader = FabricLoader.getInstance();
        try {
            Path from = loader.getConfigDir().resolve(OLD), to = loader.getConfigDir().resolve(NEW);
            if (Files.isDirectory(from) && !Files.exists(to)) {
                try {
                    Files.move(from, to);
                } catch (IOException locked) {
                    // a file inside is open somewhere: copy instead, the old folder stays
                    Path part = loader.getConfigDir().resolve(NEW + ".part");
                    copy(from, part);
                    Files.move(part, to);
                }
                GhostMod.LOGGER.info("Settings moved to config/{}", NEW);
            }
        } catch (IOException | RuntimeException e) {
            GhostMod.LOGGER.warn("Could not move the old settings", e);
        }
        try {
            Path options = loader.getGameDir().resolve("options.txt");
            if (!Files.isRegularFile(options)) return;
            String text = Files.readString(options, StandardCharsets.UTF_8);
            if (!text.contains("key_key." + OLD + ".") || text.contains("key_key." + NEW + ".")) return;
            Path part = options.resolveSibling("options.txt." + NEW);
            Files.writeString(part, text.replace("key_key." + OLD + ".", "key_key." + NEW + "."), StandardCharsets.UTF_8);
            Files.move(part, options, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            GhostMod.LOGGER.warn("Could not move the old key binds", e);
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        try (var files = Files.walk(from)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) Files.createDirectories(target);
                else Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
