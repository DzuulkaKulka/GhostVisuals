package com.astravisuals.client.discord;

import java.io.Closeable;
import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The connection to the Discord app on this computer. It has no Minecraft code in it. */
interface DiscordPipe extends Closeable {

    void write(byte[] data) throws IOException;

    void readFully(byte[] data) throws IOException;

    static DiscordPipe windows(int slot) throws IOException {
        RandomAccessFile file = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + slot, "rw");
        return new DiscordPipe() {
            @Override
            public void write(byte[] data) throws IOException {
                file.write(data);
            }

            @Override
            public void readFully(byte[] data) throws IOException {
                file.readFully(data);
            }

            @Override
            public void close() throws IOException {
                file.close();
            }
        };
    }

    /** Linux and Mac: a socket file in the folder for temporary files, deeper for Flatpak and Snap versions. */
    static DiscordPipe socket(int slot) throws IOException {
        Set<String> folders = new LinkedHashSet<>();
        for (String name : List.of("XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP")) {
            String value = System.getenv(name);
            if (value != null && !value.isBlank()) folders.add(value);
        }
        folders.add("/tmp");
        for (String folder : folders) {
            for (String inside : List.of("", "app/com.discordapp.Discord", "app/com.discordapp.DiscordCanary",
                    "app/dev.vencord.Vesktop", "snap.discord", "snap.discord-canary")) {
                Path path = Path.of(folder, inside, "discord-ipc-" + slot);
                if (!Files.exists(path)) continue;
                SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
                try {
                    channel.connect(UnixDomainSocketAddress.of(path));
                    return socket(channel);
                } catch (IOException | RuntimeException e) {
                    channel.close(); // left over from a closed Discord
                }
            }
        }
        throw new FileNotFoundException("No Discord on slot " + slot);
    }

    private static DiscordPipe socket(SocketChannel channel) {
        return new DiscordPipe() {
            @Override
            public void write(byte[] data) throws IOException {
                ByteBuffer buffer = ByteBuffer.wrap(data);
                while (buffer.hasRemaining()) channel.write(buffer);
            }

            @Override
            public void readFully(byte[] data) throws IOException {
                ByteBuffer buffer = ByteBuffer.wrap(data);
                while (buffer.hasRemaining()) {
                    if (channel.read(buffer) < 0) throw new EOFException("Discord closed");
                }
            }

            @Override
            public void close() throws IOException {
                channel.close();
            }
        };
    }
}
