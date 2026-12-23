package com.ametrin.structures.link;

import com.ametrin.structures.util.ASLog;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;
import java.util.List;

/// Notices changes in the template folders of resource folders, using events from the operating system.
final class TemplateWatcher implements AutoCloseable {
    // A git checkout changes many files in a row.
    private static final int QUIET_TICKS = 10;

    private final List<Path> roots;
    private final WatchService service;
    private int ticksUntilQuiet;

    TemplateWatcher(List<Path> roots) throws IOException {
        this.roots = roots;
        service = FileSystems.getDefault().newWatchService();
        try {
            watchFolders();
        } catch (IOException exception) {
            close();
            throw exception;
        }
    }

    /// Call every tick.
    ///
    /// @return whether something changed, once the changes have stopped for a moment
    boolean poll() {
        var changed = false;
        for (var key = service.poll(); key != null; key = service.poll()) {
            key.pollEvents();
            key.reset();
            changed = true;
        }
        if (changed) {
            ticksUntilQuiet = QUIET_TICKS;
            return false;
        }
        if (ticksUntilQuiet == 0 || --ticksUntilQuiet > 0) {
            return false;
        }
        try {
            watchFolders();
        } catch (IOException exception) {
            ASLog.warn("could not watch all template folders in {}: {}", roots, exception.toString());
        }
        return true;
    }

    // A watched folder doesn't report changes in its subfolders, and has to be watched again after it was deleted. Watching one twice does nothing.
    private void watchFolders() throws IOException {
        for (var root : roots) {
            Files.walkFileTree(root, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) throws IOException {
                    if (!folder.equals(root) && !canHoldTemplates(root.relativize(folder))) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    try {
                        folder.register(service, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
                        return FileVisitResult.CONTINUE;
                    } catch (NoSuchFileException exception) {
                        // Deleted since it was listed, which the parent reports.
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exception) {
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    // `data/<namespace>/structure/**` and the folders above it.
    private static boolean canHoldTemplates(Path folder) {
        return folder.startsWith("data") && (folder.getNameCount() < 3 || folder.getName(2).toString().equals("structure"));
    }

    @Override
    public void close() {
        try {
            service.close();
        } catch (IOException exception) {
            ASLog.warn("could not stop watching the templates: {}", exception.toString());
        }
    }
}
