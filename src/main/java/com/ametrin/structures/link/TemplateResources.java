package com.ametrin.structures.link;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplatePathFactory;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/// The templates in the project's resource folders. The running game reads the built resources instead, so it doesn't see changes to these.
/// Links to templates without a folder here can only pull, from the game's resources.
public record TemplateResources(List<Path> roots) {
    public static final String SOURCES_PROPERTY = "ametrin_structures.template_sources";
    private static final TemplateResources PROJECT = new TemplateResources(projectRoots());

    /// Without any folders outside a development environment.
    public static TemplateResources project() {
        return PROJECT;
    }

    private static List<Path> projectRoots() {
        if (FMLEnvironment.isProduction()) {
            return List.of();
        }
        var declared = System.getProperty(SOURCES_PROPERTY);
        var candidates = declared != null
                ? Arrays.stream(declared.split(File.pathSeparator)).filter(path -> !path.isBlank()).map(Path::of)
                // The standard project layout runs the game in `<project>/run`.
                : Stream.ofNullable(FMLPaths.GAMEDIR.get().toAbsolutePath().getParent()).map(project -> project.resolve("src/main/resources"));
        return candidates.filter(Files::isDirectory).toList();
    }

    /// The file of a template saved in the world, which may not exist.
    static Path savedCopy(ServerLevel level, Identifier id) {
        return level.getStructureTemplateManager().worldTemplates().createAndValidatePathToStructure(id, StructureTemplateManager.WORLD_STRUCTURE_LISTER);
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

    /// In the format of template files.
    static byte[] compress(CompoundTag template) throws IOException {
        var data = new ByteArrayOutputStream();
        NbtIo.writeCompressed(template, data);
        return data.toByteArray();
    }

    static CompoundTag decompress(byte[] data) throws IOException {
        return NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.unlimitedHeap());
    }

    static void write(Path file, byte[] data) throws IOException {
        Files.createDirectories(file.getParent());
        // Written next to it first, so a failure doesn't leave half a template.
        var temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            Files.write(temporary, data);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
