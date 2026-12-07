package com.ametrin.structures.fixture;

import com.ametrin.structures.registry.ASAttachments;
import com.ametrin.structures.registry.ASFixtures;
import com.ametrin.structures.util.ASLog;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/// A block with an inventory that doesn't take a loot table, like a brewing stand or a furnace, filled from `loot_table` when the
/// structure generates. Unlike [LootContainerFixture], the loot is rolled once the chunk finishes generating instead of
/// when a player first opens it. Each item goes into an
/// empty slot that accepts it, preferring the slot that accepts the fewest kinds of items. That way
/// blaze powder ends up in a brewing stand's fuel slot. Ties are broken randomly, and items that don't
/// fit anywhere are dropped.
///
/// A brewing stand's bottles follow the loot. The stand sets them itself once it ticks, so `block`
/// leaves them out.
public record FillContainerFixture(ResourceKey<LootTable> lootTable, BlockState block) implements Fixture {
    private static final Map<BlockEntityType<?>, int[]> SLOT_BREADTH = new ConcurrentHashMap<>();

    public static final FixtureField<ResourceKey<LootTable>> LOOT_TABLE = FixtureField.required("loot_table", FieldType.registryKey(Registries.LOOT_TABLE));
    // Blocks that take a loot table are left to LootContainerFixture, which rolls the loot when a player opens them.
    public static final FixtureField<BlockState> BLOCK = FixtureField.required(
            "block",
            BlockStateMerging.mergedBlockState(List.of(BrewingStandBlock.HAS_BOTTLE))
                    .validated(state -> Fixtures.isContainer(state) && !Fixtures.isLootContainer(state), "the block must have an inventory and not take a loot table, use loot_container for those"));
    public static final List<FixtureField<?>> FIELDS = List.of(LOOT_TABLE, BLOCK);
    public static final MapCodec<FillContainerFixture> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    LOOT_TABLE.forGetter(FillContainerFixture::lootTable),
                    BLOCK.forGetter(FillContainerFixture::block))
            .apply(instance, FillContainerFixture::new));

    @Override
    public void apply(FixtureContext context) {
        context.placeBlock(block);
        if (!(context.level().getBlockEntity(context.actionBlockPos()) instanceof BlockEntity blockEntity && blockEntity instanceof Container)) {
            return;
        }
        var pending = new PendingLoot(lootTable, context.random().nextLong());
        if (context.level() instanceof ServerLevel level) {
            pending.fill(blockEntity, level);
        } else {
            blockEntity.setData(ASAttachments.PENDING_LOOT, pending);
        }
    }

    public static void fillPending(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        var chunk = event.getChunk();
        // Also loads block entities saved before the chunk finished generating. Vanilla loads them once the chunk ticks anyway.
        for (var pos : chunk.getBlockEntitiesPos()) {
            if (chunk.getBlockEntity(pos) instanceof BlockEntity blockEntity && blockEntity.hasData(ASAttachments.PENDING_LOOT)) {
                Fixtures.afterChunkLoad(level, () -> {
                    if (!blockEntity.isRemoved() && blockEntity.getExistingDataOrNull(ASAttachments.PENDING_LOOT) instanceof PendingLoot pending) {
                        pending.fill(blockEntity, level);
                        blockEntity.removeData(ASAttachments.PENDING_LOOT);
                        blockEntity.setChanged();
                    }
                });
            }
        }
    }

    /// Puts each stack into empty slots of `container`, splitting it to fit. `judge`, a container of the
    /// same kind, decides which slots accept it. The [narrowest][#breadth(Container)] accepting slot is
    /// used, so blaze powder goes into a brewing stand's fuel slot instead of the ingredient slot. Ties
    /// are broken randomly.
    ///
    /// @return what didn't fit
    static List<ItemStack> fill(Container container, Container judge, List<ItemStack> items, RandomSource random) {
        var slots = IntStream.range(0, container.getContainerSize()).boxed().collect(Collectors.toCollection(ArrayList::new));
        Util.shuffle(slots, random);
        var breadth = breadth(judge);
        // A stable sort, so equally narrow slots keep their random order.
        slots.sort(Comparator.comparingInt(slot -> slot < breadth.length ? breadth[slot] : Integer.MAX_VALUE));
        var leftOver = new ArrayList<ItemStack>();
        for (var stack : items) {
            for (var iterator = slots.iterator(); iterator.hasNext() && !stack.isEmpty(); ) {
                int slot = iterator.next();
                var portion = stack.copyWithCount(Math.min(stack.getCount(), container.getMaxStackSize(stack)));
                if (container.getItem(slot).isEmpty() && judge.canPlaceItem(slot, portion)) {
                    setItem(container, slot, portion);
                    // Some containers reject items in setItem itself, like a chiseled bookshelf with anything but books.
                    if (!container.getItem(slot).isEmpty()) {
                        stack.shrink(portion.getCount());
                        iterator.remove();
                    }
                }
            }
            if (!stack.isEmpty()) {
                leftOver.add(stack);
            }
        }
        return leftOver;
    }

    // A chiseled bookshelf updates its block when an item is set, which needs a level the generating block entity doesn't have. So its books are set directly.
    private static void setItem(Container container, int slot, ItemStack stack) {
        if (container instanceof ChiseledBookShelfBlockEntity shelf && !shelf.hasLevel()) {
            if (stack.is(ItemTags.BOOKSHELF_BOOKS)) {
                shelf.items.set(slot, stack);
            }
        } else {
            container.setItem(slot, stack);
        }
    }

    /// How many kinds of items each slot of `judge` takes, counted over every registered item.
    static int[] breadth(Container judge) {
        // Cached per block entity type. It's only used to order slots, so if a datapack changes what a slot
        // accepts, like brewing ingredients, the order is a bit off at worst.
        if (judge instanceof BlockEntity blockEntity) {
            var known = SLOT_BREADTH.computeIfAbsent(blockEntity.getType(), key -> countBreadth(judge));
            if (known.length == judge.getContainerSize()) {
                return known;
            }
        }
        return countBreadth(judge);
    }

    private static int[] countBreadth(Container judge) {
        var breadth = new int[judge.getContainerSize()];
        for (var item : BuiltInRegistries.ITEM) {
            var probe = item.getDefaultInstance();
            if (probe.isEmpty()) {
                continue;
            }
            for (int slot = 0; slot < breadth.length; slot++) {
                if (judge.canPlaceItem(slot, probe)) {
                    breadth[slot]++;
                }
            }
        }
        return breadth;
    }

    /// Loot that's rolled into a block entity once its chunk is loaded. `seed` also orders the slots.
    public record PendingLoot(ResourceKey<LootTable> lootTable, long seed) {
        public static final MapCodec<PendingLoot> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        ResourceKey.codec(Registries.LOOT_TABLE).fieldOf("loot_table").forGetter(PendingLoot::lootTable),
                        Codec.LONG.fieldOf("seed").forGetter(PendingLoot::seed))
                .apply(instance, PendingLoot::new));

        void fill(BlockEntity blockEntity, ServerLevel level) {
            if (!(blockEntity instanceof Container container)) {
                return;
            }
            var pos = blockEntity.getBlockPos();
            var params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .create(LootContextParamSets.CHEST);
            var items = level.getServer().reloadableRegistries().getLootTable(lootTable).getRandomItems(params, seed);
            var leftOver = FillContainerFixture.fill(container, container, items, RandomSource.create(seed));
            if (!leftOver.isEmpty()) {
                ASLog.debug("fixture container {} at {} had no room for {}", blockEntity.getBlockState(), pos, leftOver);
            }
        }
    }

    @Override
    public Stream<ResourceKey<?>> references() {
        return Stream.of(lootTable);
    }

    @Override
    public FixtureType type() {
        return ASFixtures.FILL_CONTAINER.get();
    }
}
