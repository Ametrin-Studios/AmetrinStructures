package com.ametrin.structures.link;

import com.ametrin.structures.ASConfig;
import com.ametrin.structures.util.ASLog;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;

/// Checks loaded links again when their build or template may have changed.
public final class LinkChecks {
    private static final Set<TemplateLinkBlockEntity> LOADED = new LinkedHashSet<>();
    private static @Nullable TemplateWatcher watcher;

    private LinkChecks() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener(LinkChecks::startWatching);
        gameBus.addListener(LinkChecks::stop);
        gameBus.addListener(LinkChecks::tick);
        gameBus.addListener(LinkChecks::checkSaved);
        gameBus.addListener(LinkChecks::checkReloaded);
    }

    static void add(TemplateLinkBlockEntity link) {
        LOADED.add(link);
    }

    static void remove(TemplateLinkBlockEntity link) {
        LOADED.remove(link);
    }

    static Stream<TemplateLinkBlockEntity> pending() {
        return LOADED.stream().filter(TemplateLinkBlockEntity::needsCheck);
    }

    // Only one per tick, because a check of a big build takes long and many links can need one at once.
    static void checkNext() {
        pending().findFirst().ifPresent(link -> link.check(TemplateResources.project()));
    }

    private static void tick(ServerTickEvent.Post event) {
        if (watcher != null && watcher.poll()) {
            LOADED.forEach(TemplateLinkBlockEntity::requestCheck);
        }
        checkNext();
    }

    // Minecraft only saves changed chunks, at most every 10 seconds each.
    private static void checkSaved(ChunkDataEvent.Save event) {
        if (ASConfig.CHECK_LINKS_ON_CHUNK_SAVE.getAsBoolean()) {
            LOADED.stream().filter(link -> link.isIn(event.getLevel(), event.getChunk().getPos())).forEach(TemplateLinkBlockEntity::requestCheck);
        }
    }

    private static void checkReloaded(OnDatapackSyncEvent event) {
        // With a player it's only for them joining.
        if (event.getPlayer() == null) {
            LOADED.forEach(TemplateLinkBlockEntity::requestCheck);
        }
    }

    private static void startWatching(ServerStartingEvent event) {
        var roots = TemplateResources.project().roots();
        if (roots.isEmpty() || !ASConfig.WATCH_TEMPLATES.getAsBoolean()) {
            return;
        }
        try {
            watcher = new TemplateWatcher(roots);
        } catch (IOException exception) {
            ASLog.warn("could not watch the templates in {}: {}", roots, exception.toString());
        }
    }

    private static void stop(ServerStoppedEvent event) {
        // Saving while stopping requests checks, which must not run in the next world.
        LOADED.clear();
        if (watcher != null) {
            watcher.close();
            watcher = null;
        }
    }
}
