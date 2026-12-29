package com.ghostvisuals.client.gui;

import com.ghostvisuals.GhostMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The player's own menu backgrounds: pictures from {@code config/ghostvisuals/backgrounds}. Each version of a file
 * gets a number for this session, so a file that is still being copied is simply tried again once it has grown.
 */
final class OwnPhotos {
    /** As many as the picker has room for; the newest ones win. */
    static final int LIMIT = 20;
    private static final long MAX_PIXELS = 64_000_000L, MAX_BYTES = 80_000_000L;

    private record Shot(String name, Path path, long time, long size) {}

    private static final List<Shot> KNOWN = new ArrayList<>();
    private static final Set<Integer> BROKEN = new HashSet<>();
    private static List<Integer> list = List.of();
    private static long read;
    private static Set<String> before;
    private static String note = "";
    private static long noted;
    /** What was set before a dropped picture took its place, to return to when it can't be read. */
    private static String previous = "";

    private OwnPhotos() {}

    static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("ghostvisuals").resolve("backgrounds");
    }

    static boolean picture(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".jfif");
    }

    /** The numbers of the pictures in the folder, newest first. */
    static List<Integer> list() {
        long now = System.nanoTime();
        if (read != 0L && now - read < 1_000_000_000L) return list;
        read = now;
        List<Shot> found = new ArrayList<>();
        if (Files.isDirectory(folder())) {
            try (Stream<Path> files = Files.list(folder())) {
                files.filter(OwnPhotos::picture).filter(Files::isRegularFile).forEach(p -> {
                    try {
                        found.add(new Shot(p.getFileName().toString(), p, Files.getLastModifiedTime(p).toMillis(), Files.size(p)));
                    } catch (IOException ignored) {
                        // gone again
                    }
                });
            } catch (IOException e) {
                GhostMod.LOGGER.warn("Could not list the menu backgrounds", e);
            }
        }
        found.sort(Comparator.comparingLong((Shot s) -> -s.time()).thenComparing(Shot::name));
        List<Integer> ids = new ArrayList<>();
        for (Shot shot : found) {
            int id = KNOWN.indexOf(shot);
            if (id < 0) {
                id = KNOWN.size();
                KNOWN.add(shot);
            }
            if (!broken(id) && ids.size() < LIMIT) ids.add(id);
        }
        list = ids;
        if (before != null) {
            // the first new picture after the plus was clicked is the one the player wants to see
            for (int id : ids) {
                if (before.contains(name(id))) continue;
                before = null;
                MenuStore.ownBackground(name(id));
                break;
            }
        }
        return list;
    }

    static int find(String name) {
        for (int id : list()) if (name(id).equals(name)) return id;
        return -1;
    }

    static String name(int id) {
        return KNOWN.get(id).name();
    }

    static String title(int id) {
        String name = name(id);
        return name.substring(0, name.lastIndexOf('.'));
    }

    private static boolean broken(int id) {
        synchronized (BROKEN) {
            return BROKEN.contains(id);
        }
    }

    /** A line for the picker about the last thing that went wrong, or "". */
    static String note() {
        return System.nanoTime() - noted < 6_000_000_000L ? note : "";
    }

    private static void note(String text) {
        note = text;
        noted = System.nanoTime();
    }

    static void openFolder() {
        try {
            Files.createDirectories(folder());
            before = new HashSet<>();
            for (int id : list()) before.add(name(id));
            Util.getPlatform().openPath(folder());
        } catch (Exception e) {
            GhostMod.LOGGER.warn("Could not open the folder for menu backgrounds", e);
            note(MenuText.tr("Nie udało się otworzyć folderu", "Could not open the folder"));
        }
    }

    /** Copies dropped pictures into the folder and shows the first one. */
    static void add(List<Path> files) {
        List<Path> pictures = files.stream().filter(OwnPhotos::picture).filter(Files::isRegularFile).toList();
        if (pictures.isEmpty()) {
            note(MenuText.tr("Tylko zdjęcia PNG i JPG", "PNG and JPG pictures only"));
            return;
        }
        Thread thread = new Thread(() -> {
            String first = null;
            try {
                Files.createDirectories(folder());
                for (Path from : pictures) {
                    Path to = folder().resolve(from.getFileName().toString());
                    if (!from.toAbsolutePath().normalize().equals(to.toAbsolutePath().normalize())) {
                        String name = to.getFileName().toString();
                        int dot = name.lastIndexOf('.');
                        for (int n = 2; Files.exists(to); n++) {
                            to = folder().resolve(name.substring(0, dot) + " " + n + name.substring(dot));
                        }
                        Files.copy(from, to);
                        Files.setLastModifiedTime(to, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
                    }
                    if (first == null) first = to.getFileName().toString();
                }
            } catch (IOException e) {
                GhostMod.LOGGER.warn("Could not copy a menu background", e);
            }
            String chosen = first;
            Minecraft.getInstance().execute(() -> {
                read = 0L;
                before = null;
                if (chosen != null) {
                    previous = MenuStore.ownBackground();
                    MenuStore.ownBackground(chosen);
                } else note(MenuText.tr("Nie udało się skopiować zdjęcia", "Could not copy the picture"));
            });
        }, "GhostVisuals background copy");
        thread.setDaemon(true);
        thread.start();
    }

    /** Reads one picture upright and cut to shape. One at a time, a photo from a phone needs a lot of memory. */
    static NativeImage decode(int id, boolean small) throws IOException {
        synchronized (OwnPhotos.class) {
            try {
                return small ? read(KNOWN.get(id).path(), 36, 25, 180) : read(KNOWN.get(id).path(), 16, 9, 2560);
            } catch (IOException | RuntimeException e) {
                synchronized (BROKEN) {
                    BROKEN.add(id);
                }
                Minecraft.getInstance().execute(() -> {
                    read = 0L;
                    if (name(id).equals(MenuStore.ownBackground())) MenuStore.ownBackground(previous);
                    note(MenuText.tr("Nie da się odczytać: ", "Could not read: ") + name(id));
                });
                throw e;
            }
        }
    }

    private static NativeImage read(Path path, int ratioW, int ratioH, int most) throws IOException {
        if (Files.size(path) > MAX_BYTES) throw new IOException("file too big");
        byte[] file = Files.readAllBytes(path);
        ByteBuffer data = MemoryUtil.memAlloc(Math.max(1, file.length));
        ByteBuffer px = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            data.put(file).flip();
            var pw = stack.mallocInt(1);
            var ph = stack.mallocInt(1);
            var pc = stack.mallocInt(1);
            if (!STBImage.stbi_info_from_memory(data, pw, ph, pc)) throw new IOException(STBImage.stbi_failure_reason());
            if ((long) pw.get(0) * ph.get(0) > MAX_PIXELS) throw new IOException("picture too big");
            px = STBImage.stbi_load_from_memory(data, pw, ph, pc, 4);
            if (px == null) throw new IOException(STBImage.stbi_failure_reason());
            int sw = pw.get(0), sh = ph.get(0), turn = orientation(file);
            boolean side = turn >= 5;
            int w = side ? sh : sw, h = side ? sw : sh;
            // the largest part of the right shape, from the middle
            double cw = Math.min(w, (double) h * ratioW / ratioH), ch = cw * ratioH / ratioW;
            double left = (w - cw) / 2, top = (h - ch) / 2;
            int ow = Math.max(1, (int) Math.min(most, Math.round(cw))), oh = Math.max(1, (int) Math.round((double) ow * ratioH / ratioW));
            NativeImage out = new NativeImage(ow, oh, false);
            for (int y = 0; y < oh; y++) {
                int y0 = Math.clamp((int) (top + y * ch / oh), 0, h - 1), y1 = Math.clamp((int) Math.round(top + (y + 1) * ch / oh), y0 + 1, h);
                for (int x = 0; x < ow; x++) {
                    int x0 = Math.clamp((int) (left + x * cw / ow), 0, w - 1), x1 = Math.clamp((int) Math.round(left + (x + 1) * cw / ow), x0 + 1, w);
                    long r = 0, g = 0, b = 0;
                    for (int v = y0; v < y1; v++) {
                        for (int u = x0; u < x1; u++) {
                            int ix = switch (turn) {
                                case 2, 3 -> sw - 1 - u;
                                case 5, 6 -> v;
                                case 7, 8 -> sw - 1 - v;
                                default -> u;
                            };
                            int iy = switch (turn) {
                                case 3, 4 -> sh - 1 - v;
                                case 5, 8 -> u;
                                case 6, 7 -> sh - 1 - u;
                                default -> v;
                            };
                            int at = (iy * sw + ix) * 4, a = px.get(at + 3) & 255;
                            // see-through parts turn dark
                            r += (px.get(at) & 255) * a;
                            g += (px.get(at + 1) & 255) * a;
                            b += (px.get(at + 2) & 255) * a;
                        }
                    }
                    long n = 255L * (y1 - y0) * (x1 - x0);
                    out.setPixel(x, y, 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
                }
            }
            return out;
        } finally {
            if (px != null) STBImage.stbi_image_free(px);
            MemoryUtil.memFree(data);
        }
    }

    /** How a phone held the camera: the orientation 1 to 8 from the EXIF part of a JPG. */
    private static int orientation(byte[] f) {
        try {
            if ((f[0] & 255) != 0xFF || (f[1] & 255) != 0xD8) return 1;
            int at = 2;
            while (at + 4 < f.length && (f[at] & 255) == 0xFF && (f[at + 1] & 255) != 0xDA) {
                int size = (f[at + 2] & 255) << 8 | f[at + 3] & 255;
                if ((f[at + 1] & 255) == 0xE1 && f[at + 4] == 'E' && f[at + 5] == 'x' && f[at + 6] == 'i' && f[at + 7] == 'f') {
                    int base = at + 10;
                    boolean little = f[base] == 'I';
                    int dir = base + number(f, base + 4, 4, little), count = number(f, dir, 2, little);
                    for (int i = 0; i < count; i++) {
                        int tag = dir + 2 + i * 12;
                        if (number(f, tag, 2, little) != 0x112) continue;
                        int value = number(f, tag + 8, 2, little);
                        return value >= 1 && value <= 8 ? value : 1;
                    }
                    return 1;
                }
                at += 2 + size;
            }
        } catch (IndexOutOfBoundsException ignored) {
            // a cut or odd header: show the picture as it is
        }
        return 1;
    }

    private static int number(byte[] f, int at, int bytes, boolean little) {
        int value = 0;
        for (int i = 0; i < bytes; i++) value |= (f[at + i] & 255) << 8 * (little ? i : bytes - 1 - i);
        return value;
    }
}
