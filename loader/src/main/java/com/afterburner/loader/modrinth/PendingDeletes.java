package com.afterburner.loader.modrinth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class PendingDeletes {
    private PendingDeletes() {}

    public static void main(final String[] args) throws Exception {
        final long pid = Long.parseLong(args[0]);
        final Path list = Path.of(args[1]);
        ProcessHandle.of(pid).ifPresent(game -> {
            try {
                game.onExit().get(7, TimeUnit.DAYS);
            } catch (final Exception e) {
            }
        });
        for (int attempt = 0; attempt < 40; attempt++) {
            if (deleteListed(list)) {
                return;
            }
            Thread.sleep(250);
        }
    }

    static synchronized boolean deleteListed(final Path list) throws IOException {
        if (!Files.exists(list)) {
            return true;
        }
        final List<String> left = new ArrayList<>();
        for (final String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            try {
                Files.deleteIfExists(Path.of(line));
            } catch (final IOException e) {
                left.add(line);
            }
        }
        if (left.isEmpty()) {
            Files.deleteIfExists(list);
            return true;
        }
        Files.write(list, left, StandardCharsets.UTF_8);
        return false;
    }
}
