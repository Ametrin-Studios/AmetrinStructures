package com.ametrin.structures.link;

import com.ametrin.structures.ASConfig;
import com.ametrin.structures.util.ASLog;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;

/// Keeps the last replaced versions of each template in the world's saved templates, so a structure block can load them.
public final class TemplateBackups {
    public static final String NAMESPACE = "ametrin_structures_backup";
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    // Renamed backups don't match, so they are kept.
    private static final Pattern FILE_NAME = Pattern.compile("\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d-\\d\\d-\\d{3}\\.nbt");

    private TemplateBackups() {}

    /// @return the backup's id, or empty when backups are turned off
    static Optional<String> add(ServerLevel level, Identifier id, byte[] data) throws IOException {
        return ASConfig.TEMPLATE_BACKUPS.getAsInt() == 0 ? Optional.empty() : Optional.of(addAlways(level, id, data));
    }

    /// Even adds it when backups are turned off.
    ///
    /// @return the backup's id
    static String addAlways(ServerLevel level, Identifier id, byte[] data) throws IOException {
        var backup = Identifier.fromNamespaceAndPath(NAMESPACE, id.getNamespace() + "/" + id.getPath() + "/" + LocalDateTime.now().format(NAME));
        var file = TemplateResources.savedCopy(level, backup);
        TemplateResources.write(file, data);
        try {
            deleteOld(file, ASConfig.TEMPLATE_BACKUPS.getAsInt());
        } catch (IOException exception) {
            ASLog.warn("could not delete old backups of template {}: {}", id, exception.toString());
        }
        return backup.toString();
    }

    // The new one always stays, even when the clock was set back.
    private static void deleteOld(Path added, int limit) throws IOException {
        if (limit == 0) {
            return;
        }
        try (var files = Files.list(added.getParent())) {
            var old = files.filter(file -> !file.equals(added) && FILE_NAME.matcher(file.getFileName().toString()).matches())
                    .sorted(Comparator.reverseOrder())
                    .skip(limit - 1)
                    .toList();
            for (var file : old) {
                Files.delete(file);
            }
        }
    }
}
