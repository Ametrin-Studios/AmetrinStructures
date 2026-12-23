package com.ametrin.structures.processor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RemoveUnsupportedProcessorTest {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState LICHEN = Blocks.GLOW_LICHEN.defaultBlockState()
            .setValue(MultifaceBlock.getFaceProperty(Direction.NORTH), true)
            .setValue(MultifaceBlock.getFaceProperty(Direction.UP), true);
    private static final BlockState LICHEN_NORTH = LICHEN.setValue(MultifaceBlock.getFaceProperty(Direction.UP), false);

    @Test
    void sidesOnTheTemplatesBlocksStayAndOthersGo() {
        var result = process(AIR, info(BlockPos.ZERO, LICHEN), info(BlockPos.ZERO.north(), STONE));
        var lichen = result.getFirst().state();
        assertTrue(MultifaceBlock.hasFace(lichen, Direction.NORTH));
        assertFalse(MultifaceBlock.hasFace(lichen, Direction.UP));
    }

    @Test
    void theWorldSupportsWhereTheTemplatePlacesNothing() {
        var lichen = process(STONE, info(BlockPos.ZERO, LICHEN)).getFirst().state();
        assertEquals(LICHEN, lichen);
    }

    @Test
    void templateAirDoesNotSupportEvenOverSolidWorld() {
        var result = process(STONE, info(BlockPos.ZERO, LICHEN), info(BlockPos.ZERO.north(), AIR), info(BlockPos.ZERO.above(), AIR));
        assertEquals(List.of(AIR, AIR, AIR), result.stream().map(StructureTemplate.StructureBlockInfo::state).toList(), "a block without sides becomes air");
    }

    @Test
    void facesTurnWithTheStructure() {
        for (var mirror : Mirror.values()) {
            for (var rotation : Rotation.values()) {
                var result = process(AIR, new StructurePlaceSettings().setMirror(mirror).setRotation(rotation), info(BlockPos.ZERO, LICHEN), info(BlockPos.ZERO.north(), STONE));
                assertEquals(LICHEN_NORTH, result.getFirst().state(), mirror + " " + rotation);
            }
        }
    }

    @Test
    void theTemplatesBlocksBeyondTheChunkSupport() {
        // The block to the north is in the next chunk. A processor that removes it takes its support away.
        var chunk = new BoundingBox(0, 0, 0, 15, 15, 15);
        var kept = process(AIR, new StructurePlaceSettings().setBoundingBox(chunk), info(BlockPos.ZERO, LICHEN), info(BlockPos.ZERO.north(), STONE));
        assertEquals(LICHEN_NORTH, kept.getFirst().state());

        var withoutStone = new StructurePlaceSettings().setBoundingBox(chunk).addProcessor(new BlockIgnoreProcessor(List.of(Blocks.STONE)));
        assertEquals(AIR, process(AIR, withoutStone, info(BlockPos.ZERO, LICHEN), info(BlockPos.ZERO.north(), STONE)).getFirst().state());
    }

    private static StructureTemplate.StructureBlockInfo info(BlockPos pos, BlockState state) {
        return new StructureTemplate.StructureBlockInfo(pos, state, (CompoundTag) null);
    }

    private static List<StructureTemplate.StructureBlockInfo> process(BlockState world, StructureTemplate.StructureBlockInfo... blocks) {
        return process(world, new StructurePlaceSettings(), blocks);
    }

    private static List<StructureTemplate.StructureBlockInfo> process(BlockState world, StructurePlaceSettings settings, StructureTemplate.StructureBlockInfo... blocks) {
        settings.addProcessor(RemoveUnsupportedProcessor.INSTANCE);
        return StructureTemplate.processBlockInfos(level(world), BlockPos.ZERO, BlockPos.ZERO, settings, List.of(blocks), null);
    }

    // Every position outside the template holds `world`.
    private static ServerLevelAccessor level(BlockState world) {
        return (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(), new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> {
            if (method.getName().equals("getBlockState")) {
                return world;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
