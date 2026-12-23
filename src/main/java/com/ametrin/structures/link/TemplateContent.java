package com.ametrin.structures.link;

import com.ametrin.structures.fixture.LegacyFixtureData;
import com.ametrin.structures.registry.ASBlocks;
import com.ametrin.structures.util.ASLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.*;

/// The blocks and entities of a template or of a build in the world.
///
/// Two contents match when placing one and capturing it again gives the other, so data that differs in every placed copy is ignored.
final class TemplateContent {
    // What the game assumes for templates without a data version, see TemplateSource.
    private static final int UNVERSIONED = 500;
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
    // Positions relative to the corner lose some precision, depending on where the build is.
    private static final double POSITION_TOLERANCE = 1.0 / 64;

    // Random whenever a structure places the block.
    private static final String LOOT_TABLE_SEED = "LootTableSeed";
    // Where the entity is and what changes while it stands around.
    private static final Set<String> IGNORED_ENTITY_DATA = Set.of(
            Entity.TAG_POS, Entity.TAG_UUID, "block_pos", "leash", "Motion", "OnGround", "fall_distance", "Air", "Fire", "PortalCooldown", "invulnerable_time",
            "TicksFrozen", "HurtTime", "HurtByTimestamp", "DeathTime", "Brain", "EggLayTime", LOOT_TABLE_SEED, "DeathLootTableSeed");
    // Saved in an order that changes between runs of the game.
    private static final List<String> UNORDERED_ENTITY_DATA = List.of("attributes", "active_effects", "Tags");
    // For mobs it counts toward 0. Only its sign makes a difference: negative for babies.
    private static final String AGE = "Age";

    private record PlacedBlock(BlockState state, @Nullable CompoundTag data) {}

    private record PlacedEntity(Vec3 pos, CompoundTag data) {}

    private final StructureTemplate template;
    private final Map<BlockPos, PlacedBlock> blocks = new HashMap<>();
    private final List<PlacedEntity> entities;

    private TemplateContent(ServerLevel level, StructureTemplate template) {
        this.template = template;
        // Passengers are saved with their vehicle, but vanilla also adds them without any data.
        template.entityInfoList.removeIf(info -> info.nbt.isEmpty());
        for (var info : blockInfos()) {
            blocks.put(info.pos(), new PlacedBlock(info.state(), comparableData(level, info)));
        }
        this.entities = template.entityInfoList.stream().map(info -> new PlacedEntity(info.pos, comparableData(level, info))).toList();
    }

    static TemplateContent capture(ServerLevel level, BlockPos corner, Vec3i size, boolean includeEntities) {
        var template = new StructureTemplate();
        template.fillFromWorld(level, corner, size, includeEntities, List.of(Blocks.STRUCTURE_VOID, ASBlocks.TEMPLATE_LINK.get()));
        return new TemplateContent(level, template);
    }

    /// Reads a saved template, upgraded from an older version if needed.
    ///
    /// @throws IllegalArgumentException when it has several palettes, because a build can only show one
    static TemplateContent read(ServerLevel level, CompoundTag saved) {
        var template = new StructureTemplate();
        template.load(level.registryAccess().lookupOrThrow(Registries.BLOCK), upgrade(level, saved));
        if (template.palettes.size() > 1) {
            throw new IllegalArgumentException("the template has " + template.palettes.size() + " palettes");
        }
        return new TemplateContent(level, template);
    }

    static CompoundTag upgrade(ServerLevel level, CompoundTag saved) {
        int version = NbtUtils.getDataVersion(saved, UNVERSIONED);
        var tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(level.getServer().getFixerUpper(), saved.copy(), version);
        LegacyFixtureData.updateTemplate(tag);
        return tag;
    }

    CompoundTag save() {
        return template.save(new CompoundTag()).copy();
    }

    Vec3i size() {
        return template.getSize();
    }

    boolean hasEntities() {
        return !entities.isEmpty();
    }

    boolean matches(TemplateContent other) {
        return size().equals(other.size()) && blocks.equals(other.blocks) && unmatchedEntities(other) == 0;
    }

    TemplateDifference compare(TemplateContent other) {
        var positions = new ArrayList<BlockPos>();
        blocks.forEach((pos, block) -> {
            if (!block.equals(other.blocks.get(pos))) {
                positions.add(pos);
            }
        });
        other.blocks.keySet().stream().filter(pos -> !blocks.containsKey(pos)).forEach(positions::add);
        positions.sort(Comparator.naturalOrder());
        return new TemplateDifference(!size().equals(other.size()), List.copyOf(positions), unmatchedEntities(other));
    }

    private int unmatchedEntities(TemplateContent other) {
        var candidates = new ArrayList<>(other.entities);
        int matched = 0;
        for (var entity : entities) {
            var match = candidates.stream()
                    .filter(candidate -> candidate.pos().distanceToSqr(entity.pos()) < POSITION_TOLERANCE * POSITION_TOLERANCE && candidate.data().equals(entity.data()))
                    .findFirst();
            if (match.isPresent()) {
                candidates.remove(match.get());
                matched++;
            }
        }
        return Math.max(entities.size(), other.entities.size()) - matched;
    }

    /// Where placing this would overwrite something that isn't part of the build it replaces, or doesn't fit into the world.
    ///
    /// @param replaced        the build's size, zero for none
    /// @param includeEntities whether entities are part of the build
    List<BlockPos> obstructions(ServerLevel level, BlockPos corner, Vec3i replaced, boolean includeEntities) {
        var obstructions = new ArrayList<BlockPos>();
        for (var pos : positions(size())) {
            var worldPos = corner.offset(pos);
            var state = level.getBlockState(worldPos);
            var obstructed = isLink(state) ? blocks.containsKey(pos) : !contains(replaced, pos) && !state.isAir();
            if (obstructed || level.isOutsideBuildHeight(worldPos)) {
                obstructions.add(worldPos);
            }
        }
        if (includeEntities) {
            var own = entitiesIn(level, corner, replaced);
            entitiesIn(level, corner, size()).stream().filter(entity -> !own.contains(entity)).map(Entity::blockPosition).forEach(obstructions::add);
        }
        return obstructions;
    }

    /// Replaces the build at `corner`, without updating the blocks around it. The chunks and their entities must be loaded.
    ///
    /// @param replaced        the build's size, zero for none
    /// @param includeEntities whether entities are part of the build. When not, the ones in it stay.
    void place(ServerLevel level, BlockPos corner, Vec3i replaced, boolean includeEntities) {
        var covered = new Vec3i(Math.max(size().getX(), replaced.getX()), Math.max(size().getY(), replaced.getY()), Math.max(size().getZ(), replaced.getZ()));
        if (includeEntities) {
            entitiesIn(level, corner, replaced).forEach(Entity::discard);
        }

        var infos = new HashMap<BlockPos, StructureTemplate.StructureBlockInfo>();
        blockInfos().forEach(info -> infos.put(info.pos(), info));
        try (var reporter = new ProblemReporter.ScopedCollector(ASLog.logger())) {
            for (var pos : positions(covered)) {
                var inside = contains(size(), pos);
                if (!inside && !contains(replaced, pos)) {
                    continue;
                }
                var worldPos = corner.offset(pos);
                if (isLink(level.getBlockState(worldPos))) {
                    continue;
                }
                var info = infos.get(pos);
                // Templates leave structure void out, so it's put back where they have no block.
                var state = info != null ? info.state() : inside ? Blocks.STRUCTURE_VOID.defaultBlockState() : Blocks.AIR.defaultBlockState();
                if (level.getBlockEntity(worldPos) != null) {
                    // An equal state would keep the old block entity and its data.
                    level.setBlock(worldPos, Blocks.BARRIER.defaultBlockState(), UPDATE_FLAGS);
                }
                level.setBlock(worldPos, state, UPDATE_FLAGS);
                var blockEntity = level.getBlockEntity(worldPos);
                if (blockEntity != null && info != null && info.nbt() != null) {
                    blockEntity.loadWithComponents(TagValueInput.create(reporter.forChild(blockEntity.problemPath()), level.registryAccess(), info.nbt()));
                    blockEntity.setChanged();
                }
            }
        }
        if (!isEmpty(covered)) {
            var box = BoundingBox.fromCorners(corner, corner.offset(covered).offset(-1, -1, -1));
            level.getBlockTicks().clearArea(box);
            level.getFluidTicks().clearArea(box);
            level.clearBlockEvents(box);
        }

        for (var info : template.entityInfoList) {
            var entity = createEntity(level, info.nbt, info.pos.add(Vec3.atLowerCornerOf(corner)), corner.offset(info.blockPos));
            if (entity != null) {
                level.addFreshEntityWithPassengers(entity);
            }
        }
    }

    private List<StructureTemplate.StructureBlockInfo> blockInfos() {
        return template.palettes.isEmpty() ? List.of() : template.palettes.getFirst().blocks();
    }

    private static boolean isLink(BlockState state) {
        return state.is(ASBlocks.TEMPLATE_LINK.get());
    }

    static boolean isEmpty(Vec3i size) {
        return size.getX() < 1 || size.getY() < 1 || size.getZ() < 1;
    }

    private static Iterable<BlockPos> positions(Vec3i size) {
        return isEmpty(size) ? List.of() : BlockPos.betweenClosed(BlockPos.ZERO, BlockPos.ZERO.offset(size).offset(-1, -1, -1));
    }

    private static boolean contains(Vec3i size, BlockPos pos) {
        return pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0 && pos.getX() < size.getX() && pos.getY() < size.getY() && pos.getZ() < size.getZ();
    }

    // The same ones a capture includes.
    private static List<Entity> entitiesIn(ServerLevel level, BlockPos corner, Vec3i size) {
        if (isEmpty(size)) {
            return List.of();
        }
        var box = AABB.encapsulatingFullBlocks(corner, corner.offset(size).offset(-1, -1, -1));
        return level.getEntitiesOfClass(Entity.class, box, entity -> !(entity instanceof Player));
    }

    // Loaded and saved once, so data from an older version of the block compares equal to what the block saves now.
    private static @Nullable CompoundTag comparableData(ServerLevel level, StructureTemplate.StructureBlockInfo info) {
        if (!(info.state().getBlock() instanceof EntityBlock entityBlock)) {
            return null;
        }
        var data = info.nbt();
        try (var reporter = new ProblemReporter.ScopedCollector(ASLog.logger())) {
            var blockEntity = entityBlock.newBlockEntity(info.pos(), info.state());
            if (blockEntity == null) {
                return null;
            }
            if (data != null) {
                blockEntity.loadWithComponents(TagValueInput.create(reporter.forChild(blockEntity.problemPath()), level.registryAccess(), data));
            }
            data = save(level, blockEntity, reporter);
        } catch (RuntimeException exception) {
            ASLog.warn("comparing {} at {} by its raw data: {}", info.state(), info.pos(), exception.toString());
            data = data == null ? new CompoundTag() : data.copy();
        }
        data.remove(LOOT_TABLE_SEED);
        removeSpawnerProgress(data);
        // These count up while the block is loaded.
        data.getListOrEmpty("bees").compoundStream().forEach(bee -> bee.remove("ticks_in_hive"));
        if (info.state().is(Blocks.END_GATEWAY)) {
            data.remove(AGE);
        }
        return data;
    }

    private static CompoundTag save(ServerLevel level, BlockEntity blockEntity, ProblemReporter reporter) {
        var output = TagValueOutput.createWithContext(reporter.forChild(blockEntity.problemPath()), level.registryAccess());
        blockEntity.saveWithId(output);
        return output.buildResult();
    }

    private static CompoundTag comparableData(ServerLevel level, StructureTemplate.StructureEntityInfo info) {
        var data = info.nbt.copy();
        var entity = createEntity(level, data, info.pos, info.blockPos);
        if (entity != null) {
            try (var reporter = new ProblemReporter.ScopedCollector(ASLog.logger())) {
                var output = TagValueOutput.createWithContext(reporter.forChild(entity.problemPath()), level.registryAccess());
                if (entity.save(output)) {
                    data = output.buildResult();
                }
            }
        }
        removeIgnored(data);
        return data;
    }

    private static void removeIgnored(CompoundTag entity) {
        IGNORED_ENTITY_DATA.forEach(entity::remove);
        entity.getInt(AGE).ifPresent(age -> entity.putInt(AGE, Integer.signum(age)));
        removeSpawnerProgress(entity);
        removeDefaultAttributes(entity);
        for (var key : UNORDERED_ENTITY_DATA) {
            entity.getList(key).ifPresent(list -> {
                var sorted = new ListTag();
                list.stream().sorted(Comparator.comparing(Tag::toString)).forEach(sorted::add);
                entity.put(key, sorted);
            });
        }
        passengers(entity).forEach(TemplateContent::removeIgnored);
    }

    // Spawners, also in minecarts, count their delay down and then pick the next of their potential spawns at random.
    private static void removeSpawnerProgress(CompoundTag data) {
        data.getList("SpawnPotentials").ifPresent(potentials -> {
            data.remove("Delay");
            if (potentials.size() > 1) {
                data.remove("SpawnData");
            }
        });
    }

    // Entities add attributes to their data as soon as something reads them, without changing the value.
    private static void removeDefaultAttributes(CompoundTag entity) {
        var type = entity.read(Entity.TAG_ID, EntityType.CODEC);
        entity.getList("attributes").ifPresent(attributes -> attributes.removeIf(tag -> tag instanceof CompoundTag attribute
                && attribute.getListOrEmpty("modifiers").isEmpty()
                && type.flatMap(TemplateContent::defaultAttributes)
                .flatMap(defaults -> attribute.read("id", BuiltInRegistries.ATTRIBUTE.holderByNameCodec()).filter(defaults::hasAttribute).map(defaults::getBaseValue))
                .equals(attribute.getDouble("base"))));
    }

    @SuppressWarnings("unchecked")
    private static Optional<AttributeSupplier> defaultAttributes(EntityType<?> type) {
        return DefaultAttributes.hasSupplier(type) ? Optional.of(DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type)) : Optional.empty();
    }

    private static @Nullable Entity createEntity(ServerLevel level, CompoundTag data, Vec3 pos, BlockPos blockPos) {
        var tag = data.copy();
        tag.store(Entity.TAG_POS, Vec3.CODEC, pos);
        if (tag.contains("block_pos")) {
            tag.store("block_pos", BlockPos.CODEC, blockPos);
        }
        removeIds(tag);
        try {
            return EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), EntityProcessor.NOP);
        } catch (RuntimeException exception) {
            ASLog.warn("could not create the template's {}: {}", data.getStringOr("id", "entity"), exception.toString());
            return null;
        }
    }

    // Every copy needs its own.
    private static void removeIds(CompoundTag entity) {
        entity.remove(Entity.TAG_UUID);
        passengers(entity).forEach(TemplateContent::removeIds);
    }

    private static List<CompoundTag> passengers(CompoundTag entity) {
        return entity.getListOrEmpty(Entity.TAG_PASSENGERS).compoundStream().toList();
    }
}
