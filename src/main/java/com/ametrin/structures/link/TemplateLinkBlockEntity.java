package com.ametrin.structures.link;

import com.ametrin.structures.registry.ASBlockEntities;
import com.ametrin.structures.util.ASLog;
import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BoundingBoxRenderable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public class TemplateLinkBlockEntity extends BlockEntity implements BoundingBoxRenderable, BeaconBeamOwner {
    public static final class Keys {
        public static final String NO_PROJECT = "block.ametrin_structures.template_link.no_project";
        public static final String NO_FOLDERS = "block.ametrin_structures.template_link.no_folders";
        public static final String NO_TEMPLATE = "block.ametrin_structures.template_link.no_template";
        public static final String INVALID_TEMPLATE = "block.ametrin_structures.template_link.invalid_template";
        public static final String NO_NAMESPACE = "block.ametrin_structures.template_link.no_namespace";
        public static final String NO_SIZE = "block.ametrin_structures.template_link.no_size";
        public static final String NOT_LOADED = "block.ametrin_structures.template_link.not_loaded";
        public static final String FAILED = "block.ametrin_structures.template_link.failed";
        public static final String CHANGED = "block.ametrin_structures.template_link.changed";
        public static final String OBSTRUCTED = "block.ametrin_structures.template_link.obstructed";
        public static final String PUSHED = "block.ametrin_structures.template_link.pushed";
        public static final String PULLED = "block.ametrin_structures.template_link.pulled";
        public static final String BACKUP = "block.ametrin_structures.template_link.backup";
        public static final String SAVED = "block.ametrin_structures.template_link.saved";
        public static final String MOVED = "block.ametrin_structures.template_link.moved";

        private Keys() {}
    }

    private static final String TEMPLATE_KEY = "template";
    private static final String OFFSET_KEY = "offset";
    private static final String SIZE_KEY = "size";
    private static final String INCLUDE_ENTITIES_KEY = "include_entities";
    private static final String BASE_KEY = "base";
    private static final String REPORT_KEY = "report";

    private static final BlockPos DEFAULT_OFFSET = new BlockPos(1, 0, 1);
    private static final int SHOWN_OBSTRUCTIONS = 3;

    record Result(boolean success, Component message) {}

    /// @param build null when it wasn't compared
    private record Check(LinkReport report, @Nullable TemplateContent build) {
        static Check problem(Component problem) {
            return new Check(LinkReport.problem(problem), null);
        }
    }

    /// @param source where it was read from
    /// @param stamp  changes when the source does
    /// @param data   compressed, because the uncompressed template takes much more memory
    private record Loaded(Object source, Object stamp, byte[] data, TemplateContent content) {}

    private String template = "";
    private BlockPos offset = DEFAULT_OFFSET;
    private Vec3i size = Vec3i.ZERO;
    private boolean includeEntities;
    // What the build and the resources last agreed on. The whole template, because a hash would change when Minecraft's format does.
    // Compressed, because it's copied whenever the block entity is saved.
    private byte @Nullable [] base;

    private LinkReport report = LinkReport.NONE;
    private @Nullable TemplateContent baseContent;
    private @Nullable Loaded resource;
    private boolean checked;

    public TemplateLinkBlockEntity(BlockPos pos, BlockState state) {
        super(ASBlockEntities.TEMPLATE_LINK.get(), pos, state);
    }

    public LinkReport report() {
        return report;
    }

    public LinkSettings settings() {
        return new LinkSettings(isLinked(), template, offset, size, includeEntities);
    }

    public void configure(LinkSettings settings) {
        if (settings.equals(settings())) {
            return;
        }
        if (!settings.template().equals(template)) {
            base = null;
            baseContent = null;
        }
        template = settings.template();
        offset = settings.offset();
        size = settings.size();
        includeEntities = settings.includeEntities();
        if (level != null && settings.linked() != isLinked()) {
            level.setBlock(worldPosition, getBlockState().setValue(TemplateLinkBlock.LINKED, settings.linked()), Block.UPDATE_CLIENTS);
        }
        changed();
    }

    /// Applies a player's changes from the screen.
    public void edit(ServerLevel level, LinkSettings settings) {
        if (settings.canReplace(settings())) {
            configure(settings);
            check(level, TemplateResources.project());
        }
    }

    /// Runs an action for a player.
    ///
    /// @return what to tell them
    public Component run(ServerLevel level, LinkAction action, String template, LinkStatus expected) {
        var result = run(level, TemplateResources.project(), action, template, expected);
        return result.success() ? result.message() : result.message().copy().withStyle(ChatFormatting.RED);
    }

    private boolean isLinked() {
        return getBlockState().getValue(TemplateLinkBlock.LINKED);
    }

    boolean isIn(LevelAccessor level, ChunkPos chunk) {
        return this.level == level && box(size).intersectingChunks().anyMatch(chunk::equals);
    }

    void requestCheck() {
        checked = false;
    }

    boolean needsCheck() {
        return !checked && level instanceof ServerLevel serverLevel && isLoaded(serverLevel, size);
    }

    void check(TemplateResources resources) {
        if (level instanceof ServerLevel serverLevel) {
            check(serverLevel, resources);
        }
    }

    /// Compares the build, the base and the resources, and tells clients the result.
    ///
    /// @return the build, or null when it wasn't compared
    @Nullable TemplateContent check(ServerLevel level, TemplateResources resources) {
        checked = isLoaded(level, size);
        Check result;
        try {
            result = compare(level, resources);
        } catch (IOException | RuntimeException exception) {
            result = Check.problem(Component.translatable(Keys.FAILED, exception.toString()));
        }
        if (!result.report().equals(report)) {
            report = result.report();
            sync();
        }
        return result.build();
    }

    private Check compare(ServerLevel level, TemplateResources resources) throws IOException {
        if (!isLinked()) {
            return new Check(LinkReport.NONE, null);
        }
        if (template.isBlank()) {
            return Check.problem(Component.translatable(Keys.NO_TEMPLATE));
        }
        var id = Identifier.tryParse(template);
        if (id == null) {
            return Check.problem(Component.translatable(Keys.INVALID_TEMPLATE, template));
        }

        var file = resources.file(id);
        if (file.isPresent()) {
            loadFromProject(level, file.get());
        } else {
            loadFromPacks(level, id);
        }
        var readOnly = readOnlyReason(resources, id);
        var hidden = Files.isRegularFile(TemplateResources.savedCopy(level, id));
        if (resource != null && resource.content().hasEntities() && !includeEntities) {
            // Otherwise the next push would remove them.
            includeEntities = true;
            changed();
        }
        if (TemplateContent.isEmpty(size)) {
            return resource == null ? Check.problem(Component.translatable(Keys.NO_SIZE)) : new Check(LinkReport.of(LinkStatus.OUTDATED, TemplateDifference.NONE, hidden, readOnly), null);
        }
        if (!isLoaded(level, size)) {
            return Check.problem(Component.translatable(Keys.NOT_LOADED));
        }
        var build = TemplateContent.capture(level, corner(), size, includeEntities);
        var content = resource == null ? null : resource.content();
        var difference = content == null ? TemplateDifference.NONE : build.compare(content);
        var status = LinkStatus.of(base(level), build, content, difference);
        if (status == LinkStatus.UP_TO_DATE && resource != null && (baseContent == null || !baseContent.matches(resource.content()))) {
            setBase(resource.data());
        }
        return new Check(LinkReport.of(status, difference, hidden, readOnly), build);
    }

    /// Does nothing when the template or the status isn't the one the player saw.
    Result run(ServerLevel level, TemplateResources resources, LinkAction action, String expectedTemplate, LinkStatus expected) {
        var build = check(level, resources);
        if (!template.equals(expectedTemplate) || !report.status().equals(Optional.of(expected))) {
            return new Result(false, Component.translatable(Keys.CHANGED));
        }
        var id = Identifier.parse(template);
        try {
            var result = switch (action) {
                case PUSH -> push(level, resources, id, expected, build);
                case SAVE_TO_WORLD -> saveToWorld(level, id, build);
                case PULL -> pull(level, id, expected, build);
                case MOVE_SAVED_COPY -> moveSavedCopy(level, id);
            };
            check(level, resources);
            return result;
        } catch (IOException | RuntimeException exception) {
            ASLog.error("{} failed for template {}", action.getSerializedName(), id, exception);
            return new Result(false, Component.translatable(Keys.FAILED, exception.toString()));
        }
    }

    private Result push(ServerLevel level, TemplateResources resources, Identifier id, LinkStatus status, @Nullable TemplateContent build) throws IOException {
        if (report.readOnly().isPresent()) {
            return new Result(false, report.readOnly().get());
        }
        if (build == null || status == LinkStatus.UP_TO_DATE || status == LinkStatus.OUTDATED) {
            return new Result(false, Component.translatable(Keys.CHANGED));
        }
        var message = Component.translatable(Keys.PUSHED, id.toString());
        if (status == LinkStatus.CONFLICTED && resource != null) {
            TemplateBackups.add(level, id, resource.data()).ifPresent(backup -> message.append(Component.translatable(Keys.BACKUP, backup)));
        }
        var tag = build.save();
        var data = TemplateResources.compress(tag);
        TemplateResources.write(resources.file(id).orElseThrow(), data);
        // Read again even if the file's stamp is the same.
        resource = null;
        setBase(data);
        useInGame(level, id, tag);
        return new Result(true, message);
    }

    // The base stays, since the resources don't have this version yet.
    private Result saveToWorld(ServerLevel level, Identifier id, @Nullable TemplateContent build) throws IOException {
        if (build == null) {
            return new Result(false, Component.translatable(Keys.NO_SIZE));
        }
        var file = TemplateResources.savedCopy(level, id);
        var world = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        var message = Component.translatable(Keys.SAVED, id.toString(), world.relativize(file.toAbsolutePath().normalize()).toString());
        if (Files.isRegularFile(file)) {
            var replaced = Files.readAllBytes(file);
            if (!TemplateContent.read(level, TemplateResources.decompress(replaced)).matches(build)) {
                TemplateBackups.add(level, id, replaced).ifPresent(backup -> message.append(Component.translatable(Keys.BACKUP, backup)));
            }
        }
        var tag = build.save();
        TemplateResources.write(file, TemplateResources.compress(tag));
        useInGame(level, id, tag);
        return new Result(true, message);
    }

    private Result pull(ServerLevel level, Identifier id, LinkStatus status, @Nullable TemplateContent build) throws IOException {
        if (status == LinkStatus.UP_TO_DATE || resource == null) {
            return new Result(false, Component.translatable(Keys.CHANGED));
        }
        var content = resource.content();
        if (!isLoaded(level, content.size())) {
            return new Result(false, Component.translatable(Keys.NOT_LOADED));
        }
        var obstructions = content.obstructions(level, corner(), size, includeEntities);
        if (!obstructions.isEmpty()) {
            var shown = obstructions.stream().limit(SHOWN_OBSTRUCTIONS).map(BlockPos::toShortString).collect(Collectors.joining(" / "));
            return new Result(false, Component.translatable(Keys.OBSTRUCTED, id.toString(), obstructions.size(), shown));
        }
        var message = Component.translatable(Keys.PULLED, id.toString());
        // Even an outdated build can be the only copy, for example when a push was reverted before it was committed.
        if (build != null) {
            TemplateBackups.add(level, id, TemplateResources.compress(build.save())).ifPresent(backup -> message.append(Component.translatable(Keys.BACKUP, backup)));
        }
        content.place(level, corner(), size, includeEntities);
        size = content.size();
        setBase(resource.data());
        changed();
        useInGame(level, id, TemplateResources.decompress(resource.data()));
        return new Result(true, message);
    }

    private Result moveSavedCopy(ServerLevel level, Identifier id) throws IOException {
        var saved = TemplateResources.savedCopy(level, id);
        if (!Files.isRegularFile(saved)) {
            return new Result(false, Component.translatable(Keys.CHANGED));
        }
        var backup = TemplateBackups.addAlways(level, id, Files.readAllBytes(saved));
        Files.delete(saved);
        if (resource != null) {
            useInGame(level, id, TemplateResources.decompress(resource.data()));
        } else {
            level.getStructureTemplateManager().remove(id);
        }
        return new Result(true, Component.translatable(Keys.MOVED, backup));
    }

    // The game would only see the change after the resources are built and reloaded.
    private static void useInGame(ServerLevel level, Identifier id, CompoundTag tag) {
        var template = StructureTemplate.load(level.registryAccess().lookupOrThrow(Registries.BLOCK), TemplateContent.upgrade(level, tag));
        level.getStructureTemplateManager().store(id, template);
    }

    private BlockPos corner() {
        return worldPosition.offset(offset);
    }

    private BoundingBox box(Vec3i size) {
        return BoundingBox.fromCorners(corner(), corner().offset(size).offset(-1, -1, -1));
    }

    private boolean isLoaded(ServerLevel level, Vec3i size) {
        return box(size).intersectingChunks().allMatch(chunk -> level.hasChunk(chunk.x(), chunk.z()) && level.areEntitiesLoaded(chunk.pack()));
    }

    private static Optional<Component> readOnlyReason(TemplateResources resources, Identifier id) {
        if (resources.roots().isEmpty()) {
            return Optional.of(FMLEnvironment.isProduction() ? Component.translatable(Keys.NO_PROJECT) : Component.translatable(Keys.NO_FOLDERS, TemplateResources.SOURCES_PROPERTY));
        }
        return resources.file(id).isPresent() ? Optional.empty() : Optional.of(Component.translatable(Keys.NO_NAMESPACE, id.getNamespace()));
    }

    // The templates of the installed mods and datapacks. They only change with a reload, which creates a new resource manager.
    private void loadFromPacks(ServerLevel level, Identifier id) throws IOException {
        var manager = level.getServer().getResourceManager();
        if (resource != null && resource.source().equals(id) && resource.stamp() == manager) {
            return;
        }
        resource = null;
        var file = manager.getResource(StructureTemplateManager.WORLD_STRUCTURE_LISTER.idToFile(id));
        if (file.isPresent()) {
            try (var input = file.get().open()) {
                var data = input.readAllBytes();
                resource = new Loaded(id, manager, data, TemplateContent.read(level, TemplateResources.decompress(data)));
            }
        }
    }

    private void loadFromProject(ServerLevel level, Path file) throws IOException {
        var stamp = TemplateResources.stamp(file);
        if (stamp.isEmpty()) {
            resource = null;
        } else if (resource == null || !resource.source().equals(file) || !resource.stamp().equals(stamp.get())) {
            resource = null;
            var data = Files.readAllBytes(file);
            resource = new Loaded(file, stamp.get(), data, TemplateContent.read(level, TemplateResources.decompress(data)));
        }
    }

    private @Nullable TemplateContent base(ServerLevel level) throws IOException {
        if (baseContent == null && base != null) {
            baseContent = resource != null && Arrays.equals(base, resource.data()) ? resource.content() : TemplateContent.read(level, TemplateResources.decompress(base));
        }
        return baseContent;
    }

    private void setBase(byte[] data) {
        base = data;
        baseContent = null;
        setChanged();
    }

    private void changed() {
        setChanged();
        sync();
    }

    private void sync() {
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) {
            LinkChecks.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        // Clients have their own thread.
        if (level instanceof ServerLevel) {
            LinkChecks.remove(this);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        template = input.getStringOr(TEMPLATE_KEY, "");
        offset = input.read(OFFSET_KEY, BlockPos.CODEC).orElse(DEFAULT_OFFSET);
        size = input.read(SIZE_KEY, Vec3i.CODEC).orElse(Vec3i.ZERO);
        includeEntities = input.getBooleanOr(INCLUDE_ENTITIES_KEY, false);
        base = input.read(BASE_KEY, Codec.BYTE_BUFFER).map(ByteBuffer::array).orElse(null);
        baseContent = null;
        report = input.read(REPORT_KEY, LinkReport.CODEC).orElse(LinkReport.NONE);
        checked = false;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString(TEMPLATE_KEY, template);
        output.store(OFFSET_KEY, BlockPos.CODEC, offset);
        output.store(SIZE_KEY, Vec3i.CODEC, size);
        output.putBoolean(INCLUDE_ENTITIES_KEY, includeEntities);
        output.storeNullable(BASE_KEY, Codec.BYTE_BUFFER, base == null ? null : ByteBuffer.wrap(base));
    }

    // A picked item is sent to clients, which disconnect when its data is too big.
    @SuppressWarnings("deprecation")
    @Override
    public void removeComponentsFromTag(ValueOutput output) {
        output.discard(BASE_KEY);
    }

    // Clients get the report instead of the base, which can be big.
    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        var tag = saveCustomOnly(registries);
        tag.remove(BASE_KEY);
        tag.store(REPORT_KEY, LinkReport.CODEC, registries.createSerializationContext(NbtOps.INSTANCE), report);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public Mode renderMode() {
        return Mode.BOX;
    }

    @Override
    public RenderableBox getRenderableBox() {
        return new RenderableBox(offset, size);
    }

    @Override
    public List<Section> getBeamSections() {
        return report.status().map(LinkStatus::color).filter(Objects::nonNull).map(color -> List.of(new Section(color))).orElseGet(List::of);
    }
}
