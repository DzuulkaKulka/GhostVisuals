package com.ghostvisuals.client.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Puts the downloaded file in the place of the old one, once the game is closed (Windows does not let go of it before).
 * Runs on its own, from a copy outside the jar, so it uses nothing but Java itself.
 */
public final class Swap {
    private Swap() {}

    /** Process id of the game, the old jar, the downloaded file, the new jar. */
    public static void main(String[] args) throws Exception {
        ProcessHandle game = ProcessHandle.of(Long.parseLong(args[0])).orElse(null);
        if (game != null) game.onExit().get(10, TimeUnit.MINUTES);
        Path old = Path.of(args[1]), ready = Path.of(args[2]), fresh = Path.of(args[3]);
        for (int i = 0; i < 120; i++) {
            if (swap(old, ready, fresh)) return;
            Thread.sleep(500);
        }
    }

    /** False when a file is still in use. The old version is put back if the new one cannot take its place. */
    static boolean swap(Path old, Path ready, Path fresh) {
        if (!Files.isRegularFile(ready) || !Files.isRegularFile(old)) return true;
        Path aside = old.resolveSibling(old.getFileName() + ".old");
        try {
            Files.deleteIfExists(aside);
            Files.move(old, aside);
        } catch (IOException e) {
            return false;
        }
        try {
            Files.move(ready, fresh);
        } catch (IOException e) {
            try {
                Files.move(aside, old);
            } catch (IOException again) {
                e.addSuppressed(again);
            }
            return false;
        }
        for (int i = 0; i < 20; i++) {
            try {
                Files.deleteIfExists(aside);
                break;
            } catch (IOException e) {
                try {
                    Thread.sleep(250);
                } catch (InterruptedException stop) {
                    break;
                }
            }
        }
        return true;
    }
}
