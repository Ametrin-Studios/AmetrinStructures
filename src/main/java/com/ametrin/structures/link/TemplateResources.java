package com.ametrin.structures.link;

import com.ametrin.structures.debug.ExportTemplatesCommand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplatePathFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;

/// The templates in the project's resource folders. The running game reads the built resources instead, so it doesn't see changes to these.
/// Links to templates without a folder here can only pull, from the game's resources.
record TemplateResources(List<Path> roots) {
    private static final TemplateResources PROJECT = new TemplateResources(ExportTemplatesCommand.resourceRoots());

    /// Without any folders outside a development environment.
    static TemplateResources project() {
        return PROJECT;
    }

    /// The template's file, or where it would go, or empty when no folder has data for its namespace.
    Optional<Path> file(Identifier id) {
        var candidates = roots.stream()
                .map(root -> root.resolve("data"))
                .filter(data -> Files.isDirectory(data.resolve(id.getNamespace())))
                .map(data -> new TemplatePathFactory(data).createAndValidatePathToStructure(id, StructureTemplateManager.WORLD_STRUCTURE_LISTER))
                .toList();
        return candidates.stream().filter(Files::isRegularFile).findFirst().or(() -> candidates.stream().findFirst());
    }

    /// Changes when the file does. Empty when it doesn't exist.
    static Optional<String> stamp(Path file) throws IOException {
        try {
            return Optional.of(Files.getLastModifiedTime(file).toMillis() + " " + Files.size(file));
        } catch (NoSuchFileException exception) {
            return Optional.empty();
        }
    }

    static CompoundTag read(Path file) throws IOException {
        return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
    }

    static void write(Path file, CompoundTag template) throws IOException {
        Files.createDirectories(file.getParent());
        // Written next to it first, so a failure doesn't leave half a template.
        var temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            NbtIo.writeCompressed(template, temporary);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
