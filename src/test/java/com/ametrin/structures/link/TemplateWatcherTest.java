package com.ametrin.structures.link;

import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateWatcherTest {
    @Test
    void noticesChangesInNewAndRecreatedFolders(@TempDir Path root) throws Exception {
        var templates = root.resolve("data/example/structure");
        var other = Files.createDirectories(root.resolve("data/example/recipe"));
        try (var watcher = new TemplateWatcher(List.of(root))) {
            assertFalse(changes(watcher, 300), "nothing changed yet");

            var hut = write(templates.resolve("houses/hut.nbt"), "1");
            assertTrue(changes(watcher, 15_000), "new folders");
            write(hut, "22");
            assertTrue(changes(watcher, 15_000), "a file in a new folder");

            // Like switching to a branch without the templates and back.
            FileUtils.deleteDirectory(templates.toFile());
            assertTrue(changes(watcher, 15_000), "deleted folders");
            write(hut, "1");
            assertTrue(changes(watcher, 15_000), "recreated folders");
            write(hut, "22");
            assertTrue(changes(watcher, 15_000), "a file in a recreated folder");

            write(other.resolve("bread.json"), "{}");
            assertFalse(changes(watcher, 300), "not a template");
        }
    }

    private static Path write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    // Ticks much faster than the game.
    private static boolean changes(TemplateWatcher watcher, long timeoutMillis) throws InterruptedException {
        var end = System.nanoTime() + timeoutMillis * 1_000_000;
        while (System.nanoTime() < end) {
            if (watcher.poll()) {
                return true;
            }
            Thread.sleep(5);
        }
        return false;
    }
}
