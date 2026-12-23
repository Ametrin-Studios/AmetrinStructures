package com.ametrin.structures.link;

import com.ametrin.structures.ASConfig;
import com.ametrin.structures.fixture.*;
import com.ametrin.structures.foam.FoamBlock;
import com.ametrin.structures.registry.ASBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.apache.commons.io.FileUtils;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public final class TemplateLinkGameTests {
    // The test area has a floor at Y 0.
    private static final BlockPos CORNER = new BlockPos(1, 1, 1);
    private static final Vec3i SIZE = new Vec3i(4, 3, 4);
    private static final BlockPos LINK = new BlockPos(0, 1, 0);
    private static final BlockPos OFFSET = CORNER.subtract(LINK);
    private static final Identifier LINKED = Identifier.fromNamespaceAndPath("template_link_test", "houses/hut");
    private static final List<SpawnData> SPAWNS = List.of(spawn("minecraft:zombie"), spawn("minecraft:skeleton"));

    public static final Map<String, Consumer<GameTestHelper>> TESTS = Map.ofEntries(
            Map.entry("link_fixtures_and_foam", TemplateLinkGameTests::fixturesAndFoam),
            Map.entry("link_entities", TemplateLinkGameTests::entities),
            Map.entry("link_structure_void", TemplateLinkGameTests::structureVoid),
            Map.entry("link_block_data", TemplateLinkGameTests::blockData),
            Map.entry("link_unsupported_blocks", TemplateLinkGameTests::unsupportedBlocks),
            Map.entry("link_other_size", TemplateLinkGameTests::otherSize),
            Map.entry("link_obstructions", TemplateLinkGameTests::obstructions),
            Map.entry("link_status", TemplateLinkGameTests::status),
            Map.entry("link_push_and_pull", TemplateLinkGameTests::pushAndPull),
            Map.entry("link_without_a_project", TemplateLinkGameTests::withoutAProject),
            Map.entry("link_saves_to_the_world", TemplateLinkGameTests::savesToTheWorld),
            Map.entry("link_edits_bigger_builds", TemplateLinkGameTests::editsBiggerBuilds),
            Map.entry("link_checks_saved_chunks", TemplateLinkGameTests::checksSavedChunks),
            Map.entry("link_checks_one_per_tick", TemplateLinkGameTests::checksOnePerTick),
            Map.entry("link_saves_its_base", TemplateLinkGameTests::savesItsBase),
            Map.entry("link_converts_structure_blocks", TemplateLinkGameTests::convertsStructureBlocks));

    private TemplateLinkGameTests() {}

    private static void fixturesAndFoam(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var fixture = CORNER.offset(1, 1, 1);
        helper.setBlock(fixture, ASBlocks.FIXTURE.get().defaultBlockState().setValue(FixtureBlock.ORIENTATION, FrontAndTop.EAST_UP));
        var marker = helper.getBlockEntity(fixture, FixtureBlockEntity.class);
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        marker.setFixtureData(List.of(
                WeightedFixture.MAP_CODEC.codec().encodeStart(ops, new WeightedFixture(3, LootContainerFixture.chest(BuiltInLootTables.SIMPLE_DUNGEON))).getOrThrow(),
                WeightedFixture.MAP_CODEC.codec().encodeStart(ops, new WeightedFixture(1, EntityFixture.of(EntityTypes.PIG))).getOrThrow()), registries);
        marker.setOffset(new Vec3(0, -1, 0.5));
        marker.setBecomes(Optional.of(Blocks.STONE.defaultBlockState()));
        marker.setCustomName(Component.literal("marker"));
        // Touches the foam that is about to dissolve.
        BlockPos.betweenClosed(CORNER, CORNER.offset(3, 0, 3)).forEach(pos -> helper.setBlock(pos, ASBlocks.FOAM.get()));
        var content = capture(helper);
        FoamBlock.dissolve(helper.getLevel(), helper.absolutePos(CORNER));
        replaceAndExpectNoChange(helper, content, () -> {
            helper.assertBlockPresent(ASBlocks.FOAM.get(), CORNER);
            helper.assertBlockProperty(fixture, FixtureBlock.ORIENTATION, FrontAndTop.EAST_UP);
            var placed = helper.getBlockEntity(fixture, FixtureBlockEntity.class);
            helper.assertValueEqual(placed.fixtures().size(), 2, "alternatives");
            helper.assertValueEqual(placed.offset(), new Vec3(0, -1, 0.5), "offset");
            helper.assertValueEqual(placed.declaredBecomes(), Optional.of(Blocks.STONE.defaultBlockState()), "becomes");
        });
    }

    private static void entities(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(CORNER.offset(0, 1, 3), Blocks.STONE);
        var frame = new ItemFrame(level, helper.absolutePos(CORNER.offset(0, 1, 2)), Direction.NORTH);
        frame.setItem(new ItemStack(Items.DIAMOND));
        level.addFreshEntity(frame);
        var stand = helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(3.3, 1, 3.7));
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        stand.setYRot(35);
        var cart = helper.spawn(EntityTypes.MINECART, new Vec3(3.5, 1, 1.5));
        var rider = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        rider.snapTo(cart.position());
        level.addFreshEntity(rider);
        helper.assertTrue(rider.startRiding(cart, true, false), "the stand didn't mount");
        var spawnerCart = helper.spawn(EntityTypes.SPAWNER_MINECART, new Vec3(1.5, 1, 1.5));
        setSpawns(spawnerCart.getSpawner(), 2);

        // Settle first, so the placed entities stand where the captured ones did.
        helper.runAfterDelay(3, () -> {
            var content = capture(helper);
            var vanilla = new StructureTemplate();
            vanilla.fillFromWorld(level, helper.absolutePos(CORNER), SIZE, true, List.of(Blocks.STRUCTURE_VOID));
            helper.assertTrue(TemplateContent.read(level, vanilla.save(new CompoundTag())).matches(content), "a template saved by a structure block differs");
            // The order and the defaults depend on the run and on what was read so far.
            var reordered = content.save();
            var attributes = reordered.getListOrEmpty("entities").compoundStream().map(entity -> entity.getCompoundOrEmpty("nbt")).filter(entity -> entity.contains("equipment")).findFirst().orElseThrow().getListOrEmpty("attributes");
            attributes.add(0, attributes.remove(attributes.size() - 1));
            attributes.removeIf(attribute -> attribute instanceof CompoundTag tag && tag.getStringOr("id", "").equals("minecraft:armor"));
            helper.assertTrue(TemplateContent.read(level, reordered).matches(content), "the order of attributes made a difference");
            ((CompoundTag) attributes.getFirst()).putDouble("base", 3);
            helper.assertFalse(TemplateContent.read(level, reordered).matches(content), "a changed attribute made no difference");
            showSecondSpawn(spawnerCart.getSpawner());
            helper.assertTrue(capture(helper).matches(content), "the next spawn made a difference");
            var ids = List.of(frame.getUUID(), stand.getUUID(), cart.getUUID(), rider.getUUID());
            replaceAndExpectNoChange(helper, content, () -> {
                helper.assertEntitiesPresent(EntityTypes.ARMOR_STAND, 2);
                helper.assertEntitiesPresent(EntityTypes.ITEM_FRAME, 1);
                helper.assertTrue(helper.findOneEntity(EntityTypes.MINECART).getFirstPassenger() instanceof ArmorStand, "the stand isn't riding anymore");
                helper.assertTrue(ids.stream().allMatch(id -> level.getEntity(id) == null), "an entity wasn't replaced");
                helper.findOneEntity(EntityTypes.ITEM_FRAME).setItem(new ItemStack(Items.EMERALD));
                helper.assertValueEqual(capture(helper).compare(content), new TemplateDifference(false, List.of(), 1), "difference with another item");
            });
        });
    }

    private static void structureVoid(GameTestHelper helper) {
        helper.setBlock(CORNER, Blocks.STRUCTURE_VOID);
        helper.setBlock(CORNER.above(), Blocks.STONE);
        var content = capture(helper);
        helper.setBlock(CORNER, Blocks.DIRT);
        helper.assertValueEqual(capture(helper).compare(content).blocks(), List.of(BlockPos.ZERO), "dirt instead of void");
        helper.setBlock(CORNER, Blocks.AIR);
        helper.assertValueEqual(capture(helper).compare(content).blocks(), List.of(BlockPos.ZERO), "air instead of void");
        replaceAndExpectNoChange(helper, content, () -> {
            helper.assertBlockPresent(Blocks.STRUCTURE_VOID, CORNER);
            helper.assertBlockPresent(Blocks.AIR, CORNER.above(2));
        });
    }

    private static void blockData(GameTestHelper helper) {
        helper.setBlock(CORNER, Blocks.CHEST);
        helper.getBlockEntity(CORNER, ChestBlockEntity.class).setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 42);
        var items = CORNER.offset(2, 0, 0);
        helper.setBlock(items, Blocks.CHEST);
        helper.getBlockEntity(items, ChestBlockEntity.class).setItem(5, new ItemStack(Items.DIAMOND, 3));
        var spawner = CORNER.offset(0, 0, 2);
        helper.setBlock(spawner, Blocks.SPAWNER);
        setSpawns(helper.getBlockEntity(spawner, SpawnerBlockEntity.class).getSpawner(), 2);
        var singleSpawner = CORNER.offset(1, 0, 3);
        helper.setBlock(singleSpawner, Blocks.SPAWNER);
        setSpawns(helper.getBlockEntity(singleSpawner, SpawnerBlockEntity.class).getSpawner(), 1);
        var nest = CORNER.offset(2, 0, 2);
        helper.setBlock(nest, Blocks.BEE_NEST);
        helper.getBlockEntity(nest, BeehiveBlockEntity.class).storeBee(BeehiveBlockEntity.Occupant.create(0));
        helper.setBlock(CORNER.offset(3, 0, 3), Blocks.END_GATEWAY);
        var content = capture(helper);
        showSecondSpawn(helper.getBlockEntity(spawner, SpawnerBlockEntity.class).getSpawner());
        // It only has one, so this isn't progress.
        showSecondSpawn(helper.getBlockEntity(singleSpawner, SpawnerBlockEntity.class).getSpawner());
        helper.getBlockEntity(items, ChestBlockEntity.class).setItem(6, new ItemStack(Items.DIRT));
        // Loading data doesn't reset this.
        helper.getBlockEntity(items, ChestBlockEntity.class).getPersistentData().putBoolean("added", true);
        helper.assertValueEqual(capture(helper).compare(content).blocks(), List.of(new BlockPos(2, 0, 0), new BlockPos(1, 0, 3)), "changed chest and spawner");
        // The chest is still there, so its data has to be replaced and not added to.
        replaceAndExpectNoChange(helper, content, () -> helper.assertTrue(helper.getBlockEntity(items, ChestBlockEntity.class).getItem(6).isEmpty(), "the dirt is still there"));
    }

    private static void setSpawns(BaseSpawner spawner, int count) {
        spawner.spawnPotentials = WeightedList.of(SPAWNS.subList(0, count).stream().map(spawn -> new Weighted<>(spawn, 1)).toList());
        spawner.nextSpawnData = SPAWNS.getFirst();
    }

    // As after a spawn, which needs a player nearby.
    private static void showSecondSpawn(BaseSpawner spawner) {
        spawner.spawnDelay = 300;
        spawner.nextSpawnData = SPAWNS.getLast();
    }

    private static SpawnData spawn(String entity) {
        var tag = new CompoundTag();
        tag.putString("id", entity);
        return new SpawnData(tag, Optional.empty(), Optional.empty());
    }

    // Blocks that a block update would drop, move or reconnect.
    private static void unsupportedBlocks(GameTestHelper helper) {
        set(helper, CORNER.above(), Blocks.TORCH);
        set(helper, CORNER.offset(1, 2, 1), Blocks.SAND);
        set(helper, CORNER.offset(2, 1, 1), Blocks.WATER);
        helper.getLevel().setBlock(helper.absolutePos(CORNER.offset(1, 0, 1)), Blocks.OAK_FENCE.defaultBlockState().setValue(FenceBlock.SOUTH, true), Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        var content = capture(helper);
        // Replacing every block would cause the most updates.
        BlockPos.betweenClosed(CORNER, CORNER.offset(3, 2, 3)).forEach(pos -> set(helper, pos, Blocks.DIRT));
        replaceAndExpectNoChange(helper, content, () -> helper.assertBlockPresent(Blocks.SAND, CORNER.offset(1, 2, 1)));
    }

    private static void otherSize(GameTestHelper helper) {
        helper.setBlock(CORNER, Blocks.STONE);
        var small = capture(helper, new Vec3i(2, 1, 2));
        BlockPos.betweenClosed(CORNER, CORNER.offset(3, 2, 3)).forEach(pos -> helper.setBlock(pos, Blocks.DIRT));
        var big = capture(helper);
        helper.assertTrue(small.compare(big).size(), "sizes differ");

        small.place(helper.getLevel(), helper.absolutePos(CORNER), big.size(), true);
        helper.assertTrue(capture(helper, small.size()).matches(small), "the small template isn't there");
        helper.assertBlockPresent(Blocks.AIR, CORNER.offset(3, 2, 3));
        big.place(helper.getLevel(), helper.absolutePos(CORNER), small.size(), true);
        helper.assertTrue(capture(helper).matches(big), "the big template isn't there");
        helper.succeed();
    }

    private static void obstructions(GameTestHelper helper) {
        var level = helper.getLevel();
        var corner = helper.absolutePos(CORNER);
        var content = capture(helper);
        var replaced = new Vec3i(2, 3, 4);
        // Stands outside, but reaches into the build.
        var stand = helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(0.9, 1, 1.5));
        helper.assertValueEqual(content.obstructions(level, corner, Vec3i.ZERO, true), List.of(stand.blockPosition()), "obstructions");
        helper.assertTrue(content.obstructions(level, corner, replaced, true).isEmpty(), "nothing is in the way yet");
        helper.setBlock(CORNER, Blocks.STONE);
        helper.assertTrue(content.obstructions(level, corner, replaced, true).isEmpty(), "the build itself isn't in the way");
        var outside = CORNER.offset(2, 0, 0);
        helper.setBlock(outside, Blocks.STONE);
        helper.assertValueEqual(content.obstructions(level, corner, replaced, true), List.of(helper.absolutePos(outside)), "obstructions");
        // The link never overwrites itself, so a template with a block there doesn't fit.
        helper.setBlock(outside, Blocks.AIR);
        helper.setBlock(CORNER, ASBlocks.TEMPLATE_LINK.get());
        helper.assertValueEqual(content.obstructions(level, corner, replaced, true), List.of(corner), "obstructions");
        helper.succeed();
    }

    private static void status(GameTestHelper helper) {
        var empty = capture(helper);
        helper.setBlock(CORNER, Blocks.STONE);
        var stone = capture(helper);
        helper.setBlock(CORNER, Blocks.DIRT);
        var dirt = capture(helper);
        helper.assertValueEqual(statusOf(empty, empty, empty), LinkStatus.UP_TO_DATE, "status");
        helper.assertValueEqual(statusOf(empty, stone, empty), LinkStatus.EDITED, "status");
        helper.assertValueEqual(statusOf(empty, empty, stone), LinkStatus.OUTDATED, "status");
        helper.assertValueEqual(statusOf(empty, stone, dirt), LinkStatus.CONFLICTED, "status");
        // Both made the same change.
        helper.assertValueEqual(statusOf(empty, stone, stone), LinkStatus.UP_TO_DATE, "status");
        helper.assertValueEqual(statusOf(null, stone, dirt), LinkStatus.CONFLICTED, "status");
        helper.assertValueEqual(statusOf(null, stone, null), LinkStatus.NEW, "status");
        helper.assertValueEqual(statusOf(empty, empty, null), LinkStatus.REMOVED, "status");
        helper.succeed();
    }

    private static LinkStatus statusOf(@Nullable TemplateContent base, TemplateContent build, @Nullable TemplateContent resource) {
        return LinkStatus.of(base, build, resource, resource == null ? TemplateDifference.NONE : build.compare(resource));
    }

    private static void pushAndPull(GameTestHelper helper) {
        withResources(resources -> {
            var level = helper.getLevel();
            var link = placeLink(helper, SIZE);
            var file = resources.file(LINKED).orElseThrow();
            helper.setBlock(CORNER, Blocks.STONE);
            expectStatus(helper, link, resources, LinkStatus.NEW);
            helper.assertTrue(link.run(level, resources, LinkAction.PUSH, link.settings().template(), LinkStatus.NEW).success(), "couldn't push");
            expectStatus(helper, link, resources, LinkStatus.UP_TO_DATE);
            var pushed = read(file);
            helper.assertTrue(TemplateContent.read(level, pushed).matches(capture(helper)), "something else was pushed");

            helper.setBlock(CORNER, Blocks.DIRT);
            expectStatus(helper, link, resources, LinkStatus.EDITED);
            helper.assertValueEqual(link.report().blocks(), List.of(BlockPos.ZERO), "different blocks");

            // Someone else's push: a smaller template with an entity.
            helper.setBlock(CORNER, Blocks.GOLD_BLOCK);
            var stand = helper.spawn(EntityTypes.ARMOR_STAND, CORNER.offset(1, 0, 1));
            overwrite(file, capture(helper, new Vec3i(3, 2, 3)).save());
            stand.discard();
            helper.setBlock(CORNER, Blocks.DIRT);
            expectStatus(helper, link, resources, LinkStatus.CONFLICTED);
            helper.assertFalse(link.run(level, resources, LinkAction.PUSH, link.settings().template(), LinkStatus.EDITED).success(), "pushed over a change the player didn't see");
            helper.assertTrue(link.settings().includeEntities(), "the template's entities would get lost");

            // Another template can have the same status.
            var other = LINKED.withSuffix("_other");
            var otherFile = resources.file(other).orElseThrow();
            TemplateResources.write(otherFile, TemplateResources.compress(pushed));
            var settings = link.settings();
            link.configure(new LinkSettings(true, other.toString(), settings.offset(), settings.size(), settings.includeEntities()));
            expectStatus(helper, link, resources, LinkStatus.CONFLICTED);
            helper.assertFalse(link.run(level, resources, LinkAction.PUSH, LINKED.toString(), LinkStatus.CONFLICTED).success(), "pushed over a template the player didn't see");
            helper.assertValueEqual(read(otherFile), pushed, "the other template");
            link.configure(settings);

            helper.assertTrue(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.CONFLICTED).success(), "couldn't pull");
            expectStatus(helper, link, resources, LinkStatus.UP_TO_DATE);
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, CORNER);
            helper.assertEntitiesPresent(EntityTypes.ARMOR_STAND, 1);
            helper.assertValueEqual(link.settings().size(), new Vec3i(3, 2, 3), "size");
            var backups = backups(level, LINKED);
            helper.assertValueEqual(backups.size(), 1, "backups");
            var backup = level.getStructureTemplateManager().get(backups.getFirst()).orElseThrow();
            helper.assertValueEqual(backup.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.DIRT).size(), 1, "dirt blocks in the backup");

            overwrite(file, pushed);
            expectStatus(helper, link, resources, LinkStatus.OUTDATED);
            var outside = CORNER.offset(3, 0, 0);
            helper.setBlock(outside, Blocks.BRICKS);
            helper.assertFalse(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.OUTDATED).success(), "pulled over another build");
            helper.assertBlockPresent(Blocks.BRICKS, outside);
            helper.setBlock(outside, Blocks.AIR);
            helper.assertTrue(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.OUTDATED).success(), "couldn't pull");
            expectStatus(helper, link, resources, LinkStatus.UP_TO_DATE);
            helper.assertBlockPresent(Blocks.STONE, CORNER);
            // The resources may have gone back to an older version, so the build can be the only copy.
            helper.assertValueEqual(backups(level, LINKED).size(), 2, "backups");

            helper.setBlock(CORNER, Blocks.EMERALD_BLOCK);
            expectStatus(helper, link, resources, LinkStatus.EDITED);
            helper.assertTrue(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.EDITED).success(), "couldn't revert");
            var kept = backups(level, LINKED);
            helper.assertValueEqual(kept.size(), 2, "backups after another one");
            helper.assertFalse(kept.contains(backups.getFirst()), "the oldest backup is still there");
            helper.assertTrue(kept.stream().anyMatch(id -> savedBlocks(level, id, Blocks.EMERALD_BLOCK) == 1), "the newest backup is missing");

            Files.delete(file);
            expectStatus(helper, link, resources, LinkStatus.REMOVED);
        });
        helper.succeed();
    }

    private static void withoutAProject(GameTestHelper helper) {
        var level = helper.getLevel();
        var resources = new TemplateResources(List.of());
        var link = placeLink(helper, Vec3i.ZERO);
        link.configure(new LinkSettings(true, "ametrin_structures_test:empty", OFFSET, Vec3i.ZERO, false));
        expectStatus(helper, link, resources, LinkStatus.OUTDATED);
        helper.assertTrue(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.OUTDATED).success(), "couldn't pull");
        expectStatus(helper, link, resources, LinkStatus.UP_TO_DATE);
        helper.assertValueEqual(link.settings().size(), new Vec3i(3, 2, 3), "size");

        helper.setBlock(CORNER, Blocks.GOLD_BLOCK);
        expectStatus(helper, link, resources, LinkStatus.EDITED);
        helper.assertFalse(link.run(level, resources, LinkAction.PUSH, link.settings().template(), LinkStatus.EDITED).success(), "pushed without a project");
        helper.assertTrue(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.EDITED).success(), "couldn't revert");
        expectStatus(helper, link, resources, LinkStatus.UP_TO_DATE);
        helper.succeed();
    }

    private static void savesToTheWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        var resources = new TemplateResources(List.of());
        var id = Identifier.fromNamespaceAndPath("template_link_test", "saved_to_world");
        var link = placeLink(helper, SIZE);
        link.configure(new LinkSettings(true, id.toString(), OFFSET, SIZE, false));
        helper.setBlock(CORNER, Blocks.GOLD_BLOCK);
        expectStatus(helper, link, resources, LinkStatus.NEW);
        helper.assertTrue(link.run(level, resources, LinkAction.SAVE_TO_WORLD, link.settings().template(), LinkStatus.NEW).success(), "couldn't save");
        expectStatus(helper, link, resources, LinkStatus.NEW);
        helper.assertTrue(link.report().hidden(), "the screen doesn't mention the saved copy");
        helper.assertValueEqual(savedBlocks(level, id, Blocks.GOLD_BLOCK), 1, "saved gold blocks");

        helper.setBlock(CORNER, Blocks.DIRT);
        helper.assertTrue(link.run(level, resources, LinkAction.SAVE_TO_WORLD, link.settings().template(), LinkStatus.NEW).success(), "couldn't save again");
        helper.assertValueEqual(savedBlocks(level, id, Blocks.DIRT), 1, "saved dirt blocks");
        helper.assertValueEqual(backups(level, id).size(), 1, "backups");

        int limit = ASConfig.TEMPLATE_BACKUPS.getAsInt();
        ASConfig.TEMPLATE_BACKUPS.set(0);
        try {
            helper.setBlock(CORNER, Blocks.STONE);
            helper.assertTrue(link.run(level, resources, LinkAction.SAVE_TO_WORLD, link.settings().template(), LinkStatus.NEW).success(), "couldn't save without a backup");
            helper.assertValueEqual(backups(level, id).size(), 1, "backups while turned off");
            // The saved copy may be the only one, so moving it never deletes it.
            helper.assertTrue(link.run(level, resources, LinkAction.MOVE_SAVED_COPY, link.settings().template(), LinkStatus.NEW).success(), "couldn't move the saved copy");
            helper.assertTrue(backups(level, id).stream().anyMatch(backup -> savedBlocks(level, backup, Blocks.STONE) == 1), "the saved copy is gone");
        } finally {
            ASConfig.TEMPLATE_BACKUPS.set(limit);
        }
        helper.assertTrue(level.getStructureTemplateManager().get(id).isEmpty(), "the game still uses the moved copy");
        helper.succeed();
    }

    private static void editsBiggerBuilds(GameTestHelper helper) {
        var level = helper.getLevel();
        // Like after pulling a template that's bigger than what players may enter.
        var pulled = new Vec3i(LinkSettings.MAX_SIZE + 1, 3, 4);
        var link = placeLink(helper, pulled);
        var edited = new LinkSettings(false, LINKED.toString(), OFFSET.above(), new Vec3i(pulled.getX(), 5, 4), false);
        link.edit(level, edited);
        helper.assertValueEqual(link.settings(), edited, "settings");
        link.edit(level, new LinkSettings(false, LINKED.toString(), OFFSET, pulled.offset(1, 0, 0), false));
        helper.assertValueEqual(link.settings(), edited, "settings after entering a bigger size");
        helper.succeed();
    }

    private static void checksSavedChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var resources = new TemplateResources(List.of());
        var link = placeLink(helper, Vec3i.ZERO);
        link.configure(new LinkSettings(true, "ametrin_structures_test:empty", OFFSET, Vec3i.ZERO, false));
        expectStatus(helper, link, resources, LinkStatus.OUTDATED);
        helper.assertTrue(link.run(level, resources, LinkAction.PULL, link.settings().template(), LinkStatus.OUTDATED).success(), "couldn't pull");
        // Past the check of a new link.
        helper.runAfterDelay(3, () -> {
            helper.assertValueEqual(link.report().status(), Optional.of(LinkStatus.UP_TO_DATE), "status before the change");
            helper.setBlock(CORNER, Blocks.GOLD_BLOCK);
            // Saving for real skips chunks that are still loading.
            var chunk = level.getChunkAt(helper.absolutePos(CORNER));
            NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, level, SerializableChunkData.copyOf(level, chunk)));
            helper.succeedWhen(() -> helper.assertValueEqual(link.report().status(), Optional.of(LinkStatus.EDITED), "status after saving"));
        });
    }

    private static void checksOnePerTick(GameTestHelper helper) {
        var link = placeLink(helper, SIZE);
        helper.setBlock(LINK.above(), ASBlocks.TEMPLATE_LINK.get());
        var other = helper.getBlockEntity(LINK.above(), TemplateLinkBlockEntity.class);
        // New links only take part after a tick.
        helper.runAfterDelay(2, () -> {
            link.requestCheck();
            other.requestCheck();
            // Links of other tests can be waiting too.
            var pending = LinkChecks.pending().count();
            helper.assertTrue(LinkChecks.pending().toList().containsAll(List.of(link, other)), "the links aren't waiting for a check");
            LinkChecks.checkNext();
            helper.assertValueEqual(LinkChecks.pending().count(), pending - 1, "links waiting for a check");
            helper.succeed();
        });
    }

    // From the file instead of the template in memory.
    private static int savedBlocks(ServerLevel level, Identifier id, Block block) {
        var templates = level.getStructureTemplateManager();
        templates.remove(id);
        return templates.get(id).orElseThrow().filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block).size();
    }

    private static List<Identifier> backups(ServerLevel level, Identifier id) {
        return level.getStructureTemplateManager().listTemplates()
                .filter(backup -> backup.getNamespace().equals(TemplateBackups.NAMESPACE) && backup.getPath().startsWith(id.getNamespace() + "/" + id.getPath() + "/"))
                .toList();
    }

    private static void savesItsBase(GameTestHelper helper) {
        withResources(resources -> {
            var level = helper.getLevel();
            var link = placeLink(helper, SIZE);
            expectStatus(helper, link, resources, LinkStatus.NEW);
            link.run(level, resources, LinkAction.PUSH, link.settings().template(), LinkStatus.NEW);
            var saved = link.saveWithFullMetadata(level.registryAccess());
            helper.assertFalse(link.getUpdateTag(level.registryAccess()).contains("base"), "the base is sent to clients");
            var picked = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            link.saveCustomOnly(picked);
            link.removeComponentsFromTag(picked);
            helper.assertFalse(picked.buildResult().contains("base"), "a picked item has the base");

            var loaded = (TemplateLinkBlockEntity) BlockEntity.loadStatic(link.getBlockPos(), link.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(loaded);
            helper.setBlock(CORNER, Blocks.STONE);
            // Without the base it would be conflicted.
            expectStatus(helper, loaded, resources, LinkStatus.EDITED);
            loaded.configure(new LinkSettings(false, LINKED.toString(), OFFSET, SIZE, false));
            loaded.check(level, resources);
            helper.assertValueEqual(loaded.report(), LinkReport.NONE, "report of an unlinked build");
        });
        helper.succeed();
    }

    private static void convertsStructureBlocks(GameTestHelper helper) {
        helper.setBlock(LINK, Blocks.STRUCTURE_BLOCK);
        var structureBlock = helper.getBlockEntity(LINK, StructureBlockEntity.class);
        structureBlock.setMode(StructureMode.SAVE);
        structureBlock.setStructureName(LINKED);
        structureBlock.setStructurePos(OFFSET);
        structureBlock.setStructureSize(SIZE);
        structureBlock.setIgnoreEntities(false);

        structureBlock.setRotation(Rotation.CLOCKWISE_90);
        helper.assertValueEqual(TemplateLinkItem.problem(structureBlock), Optional.of(TemplateLinkItem.Keys.ROTATED), "problem");
        structureBlock.setRotation(Rotation.NONE);
        structureBlock.setMode(StructureMode.LOAD);
        helper.assertValueEqual(TemplateLinkItem.problem(structureBlock), Optional.of(TemplateLinkItem.Keys.NOT_SAVING), "problem");
        structureBlock.setMode(StructureMode.SAVE);
        helper.assertValueEqual(TemplateLinkItem.problem(structureBlock), Optional.empty(), "problem");

        TemplateLinkItem.convert(helper.getLevel(), structureBlock);
        helper.assertValueEqual(helper.getBlockEntity(LINK, TemplateLinkBlockEntity.class).settings(), new LinkSettings(true, LINKED.toString(), OFFSET, SIZE, true), "settings");
        helper.succeed();
    }

    private static TemplateLinkBlockEntity placeLink(GameTestHelper helper, Vec3i size) {
        helper.setBlock(LINK, ASBlocks.TEMPLATE_LINK.get());
        var link = helper.getBlockEntity(LINK, TemplateLinkBlockEntity.class);
        link.configure(new LinkSettings(true, LINKED.toString(), OFFSET, size, false));
        return link;
    }

    private static void expectStatus(GameTestHelper helper, TemplateLinkBlockEntity link, TemplateResources resources, LinkStatus status) {
        link.check(helper.getLevel(), resources);
        helper.assertValueEqual(link.report().status(), Optional.of(status), "status, problem " + link.report().problem());
    }

    private static CompoundTag read(Path file) throws IOException {
        return TemplateResources.decompress(Files.readAllBytes(file));
    }

    // Tests change the file faster than its time does.
    private static void overwrite(Path file, CompoundTag template) throws IOException {
        var time = Files.getLastModifiedTime(file).toMillis();
        TemplateResources.write(file, TemplateResources.compress(template));
        Files.setLastModifiedTime(file, FileTime.fromMillis(time + 1000));
    }

    @FunctionalInterface
    private interface ResourcesTest {
        void run(TemplateResources resources) throws IOException;
    }

    /// Runs with an empty resource folder instead of the project's.
    private static void withResources(ResourcesTest test) {
        try {
            var root = Files.createTempDirectory("template_link_test");
            try {
                Files.createDirectories(root.resolve("data").resolve(LINKED.getNamespace()));
                test.run(new TemplateResources(List.of(root)));
            } finally {
                FileUtils.deleteDirectory(root.toFile());
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    // Without the updates that would drop unsupported blocks.
    private static void set(GameTestHelper helper, BlockPos pos, Block block) {
        helper.getLevel().setBlock(helper.absolutePos(pos), block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
    }

    private static TemplateContent capture(GameTestHelper helper) {
        return capture(helper, SIZE);
    }

    private static TemplateContent capture(GameTestHelper helper, Vec3i size) {
        return TemplateContent.capture(helper.getLevel(), helper.absolutePos(CORNER), size, true);
    }

    /// Writes the content to a file's bytes, places what they hold over the current build and expects the same content right after and some ticks later.
    private static void replaceAndExpectNoChange(GameTestHelper helper, TemplateContent content, Runnable check) {
        var read = TemplateContent.read(helper.getLevel(), throughFile(content));
        var none = TemplateDifference.NONE;
        helper.assertValueEqual(read.compare(content), none, "difference after saving");
        read.place(helper.getLevel(), helper.absolutePos(CORNER), SIZE, true);
        helper.assertValueEqual(capture(helper).compare(content), none, "difference after placing");
        helper.runAfterDelay(10, () -> {
            helper.assertValueEqual(capture(helper).compare(content), none, "difference 10 ticks later");
            check.run();
            helper.succeed();
        });
    }

    private static CompoundTag throughFile(TemplateContent content) {
        try {
            return TemplateResources.decompress(TemplateResources.compress(content.save()));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
