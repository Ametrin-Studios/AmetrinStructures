package com.ametrin.structures.processor;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/// The replace processor as a datapack author writes it. Runs on a server so block tags are bound.
@ExtendWith(EphemeralTestServerProvider.class)
class ReplaceBlockProcessorTest {
    private static final BlockState NORTH_TOP_OAK_STAIRS = Blocks.OAK_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.NORTH)
            .setValue(StairBlock.HALF, Half.TOP);

    /// The server only starts when a test asks for it, and block tags are only bound once it has.
    @BeforeAll
    static void bindTags(MinecraftServer server) {}

    @Test
    void conditionsRoundTrip() {
        for (String json : new String[]{"\"minecraft:oak_planks\"", "\"#minecraft:stairs\""}) {
            JsonElement written = ReplaceBlockProcessor.Condition.CODEC
                    .encodeStart(JsonOps.INSTANCE, condition(json))
                    .getOrThrow();
            assertEquals(JsonParser.parseString(json), written);
        }
    }

    @Test
    void aBlockMatchesEveryStateATagItsMembersAndAStateOnlyItself() {
        assertTrue(condition("\"minecraft:oak_stairs\"").test(NORTH_TOP_OAK_STAIRS));
        assertFalse(condition("\"minecraft:oak_stairs\"").test(Blocks.SPRUCE_STAIRS.defaultBlockState()));
        assertTrue(condition("\"#minecraft:stairs\"").test(Blocks.SPRUCE_STAIRS.defaultBlockState()));
        assertFalse(condition("\"#minecraft:stairs\"").test(Blocks.OAK_PLANKS.defaultBlockState()));
        var state = condition("{\"id\":\"minecraft:oak_stairs\",\"properties\":{\"facing\":\"north\",\"half\":\"top\"}}");
        assertTrue(state.test(NORTH_TOP_OAK_STAIRS));
        assertFalse(state.test(NORTH_TOP_OAK_STAIRS.setValue(StairBlock.FACING, Direction.EAST)));
    }

    @Test
    void preserveStateKeepsTheShapeOfTheReplacedBlock() {
        var declared = processor("{\"condition\":\"#minecraft:stairs\",\"chance\":1,\"change_to\":\"minecraft:spruce_stairs\"}");
        assertEquals(Blocks.SPRUCE_STAIRS.defaultBlockState(), process(declared, NORTH_TOP_OAK_STAIRS), "without it the target is placed as declared");
        var processor = processor(
                "{\"condition\":\"#minecraft:stairs\",\"chance\":1,\"change_to\":\"minecraft:spruce_stairs\",\"preserve_state\":true}");
        assertEquals(
                Blocks.SPRUCE_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.NORTH)
                        .setValue(StairBlock.HALF, Half.TOP),
                process(processor, NORTH_TOP_OAK_STAIRS));
    }

    @Test
    void theBuilderWritesWhatADatapackAuthorWould() {
        for (var entry : Map.of(
                "{'condition':'minecraft:air','change_to':'minecraft:cobweb'}",
                ReplaceBlockProcessor.replace(Blocks.AIR).with(Blocks.COBWEB),
                "{'condition':'#minecraft:stairs','chance':0.5,'change_to':[{'data':'minecraft:oak_stairs','weight':3},{'data':'minecraft:spruce_stairs','weight':1}],'preserve_state':true}",
                ReplaceBlockProcessor.replace(BlockTags.STAIRS).chance(0.5F).with(3, Blocks.OAK_STAIRS).with(Blocks.SPRUCE_STAIRS).preserveState()
        ).entrySet()) {
            var json = JsonParser.parseString(entry.getKey().replace('\'', '"'));
            assertEquals(json, encode(entry.getValue().build()));
            assertEquals(json, encode(processor(json.toString())), "reads back");
        }
    }

    @Test
    void replacementsArePickedByWeightAmongTheReplacedBlocks() {
        var processor = ReplaceBlockProcessor.replace(Blocks.STONE).chance(0.2F).with(3, Blocks.ANDESITE).with(Blocks.DIORITE).build();
        var counts = BlockPos.betweenClosedStream(0, 0, 0, 39, 39, 39)
                .map(pos -> new StructureTemplate.StructureBlockInfo(pos.immutable(), Blocks.STONE.defaultBlockState(), (CompoundTag) null))
                .collect(Collectors.groupingBy(info -> process(processor, info).state().getBlock(), Collectors.counting()));
        assertEquals(Set.of(Blocks.STONE, Blocks.ANDESITE, Blocks.DIORITE), counts.keySet());
        assertEquals(0.15, counts.get(Blocks.ANDESITE) / 64_000.0, 0.01);
        assertEquals(0.05, counts.get(Blocks.DIORITE) / 64_000.0, 0.01);
    }

    @Test
    void anEmptyPaletteIsRejected() {
        assertThrows(IllegalStateException.class, () -> ReplaceBlockProcessor.replace(Blocks.STONE).build());
        var json = JsonParser.parseString("{\"condition\":\"minecraft:stone\",\"change_to\":[]}");
        assertTrue(ReplaceBlockProcessor.CODEC.codec().parse(JsonOps.INSTANCE, json).isError());
    }

    @Test
    void chanceZeroNeverReplaces() {
        var processor = processor("{\"condition\":\"minecraft:oak_stairs\",\"chance\":0,\"change_to\":\"minecraft:air\"}");
        assertEquals(NORTH_TOP_OAK_STAIRS, process(processor, NORTH_TOP_OAK_STAIRS));
    }

    @Test
    void blockEntityDataOnlyStaysWithTheSameBlockOrPreservedState() {
        var data = new CompoundTag();
        data.putString("LootTable", "minecraft:chests/simple_dungeon");
        var chest = new StructureTemplate.StructureBlockInfo(BlockPos.ZERO, Blocks.CHEST.defaultBlockState(), data);
        var toBarrel = processor("{\"condition\":\"minecraft:chest\",\"chance\":1,\"change_to\":\"minecraft:barrel\"}");
        var toChest = processor("{\"condition\":\"minecraft:chest\",\"chance\":1,\"change_to\":{\"id\":\"minecraft:chest\",\"properties\":{\"facing\":\"east\"}}}");
        var preserving = processor("{\"condition\":\"minecraft:chest\",\"chance\":1,\"change_to\":\"minecraft:barrel\",\"preserve_state\":true}");
        assertNull(process(toBarrel, chest).nbt());
        assertEquals(data, process(toChest, chest).nbt());
        assertEquals(data, process(preserving, chest).nbt());
    }

    private static ReplaceBlockProcessor.Condition condition(String json) {
        return ReplaceBlockProcessor.Condition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    private static ReplaceBlockProcessor processor(String json) {
        return ReplaceBlockProcessor.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    private static JsonElement encode(ReplaceBlockProcessor processor) {
        return ReplaceBlockProcessor.CODEC.codec().encodeStart(JsonOps.INSTANCE, processor).getOrThrow();
    }

    private static BlockState process(ReplaceBlockProcessor processor, BlockState state) {
        return process(processor, new StructureTemplate.StructureBlockInfo(BlockPos.ZERO, state, (CompoundTag) null)).state();
    }

    @SuppressWarnings("DataFlowIssue") // the processor never reads the level
    private static StructureTemplate.StructureBlockInfo process(ReplaceBlockProcessor processor, StructureTemplate.StructureBlockInfo info) {
        return processor.processBlock(null, BlockPos.ZERO, BlockPos.ZERO, info, info, new StructurePlaceSettings(), null);
    }
}
