package com.ametrin.structures.processor;

import com.ametrin.structures.registry.ASProcessors;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/// Support comes from the template's own blocks first, then from the world.
public final class RemoveUnsupportedProcessor extends StructureProcessor {
    public static final RemoveUnsupportedProcessor INSTANCE = new RemoveUnsupportedProcessor();
    public static final MapCodec<RemoveUnsupportedProcessor> CODEC = MapCodec.unit(INSTANCE);

    private RemoveUnsupportedProcessor() {}

    // Runs on the whole processed template, since the world doesn't contain the template's blocks yet.
    @Override
    public List<StructureTemplate.StructureBlockInfo> finalizeProcessing(
            ServerLevelAccessor level,
            BlockPos position,
            BlockPos referencePos,
            List<StructureTemplate.StructureBlockInfo> original,
            List<StructureTemplate.StructureBlockInfo> processed,
            StructurePlaceSettings settings) {
        if (processed.stream().noneMatch(info -> info.state().getBlock() instanceof MultifaceBlock)) {
            return processed;
        }
        var chunkBox = settings.getBoundingBox();
        var placed = new HashMap<BlockPos, BlockState>();
        processed.forEach(info -> placed.put(info.pos(), info.state()));
        var result = new ArrayList<StructureTemplate.StructureBlockInfo>(processed.size());
        for (var info : processed) {
            // Blocks outside the chunk aren't placed, and their surroundings may not be loaded.
            if (!(info.state().getBlock() instanceof MultifaceBlock) || chunkBox != null && !chunkBox.isInside(info.pos())) {
                result.add(info);
                continue;
            }
            var state = info.state();
            for (var direction : Direction.values()) {
                if (MultifaceBlock.hasFace(state, direction) && !isSupported(level, info.pos(), toWorld(direction, settings), placed, settings)) {
                    state = state.setValue(MultifaceBlock.getFaceProperty(direction), false);
                }
            }
            result.add(MultifaceBlock.availableFaces(state).isEmpty()
                    ? new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null)
                    : new StructureTemplate.StructureBlockInfo(info.pos(), state, info.nbt()));
        }
        return result;
    }

    private static boolean isSupported(ServerLevelAccessor level, BlockPos pos, Direction direction, Map<BlockPos, BlockState> placed, StructurePlaceSettings settings) {
        var neighborPos = pos.relative(direction);
        var neighbor = placed.get(neighborPos);
        var state = neighbor == null ? level.getBlockState(neighborPos) : neighbor.mirror(settings.getMirror()).rotate(settings.getRotation());
        return MultifaceBlock.canAttachTo(level, direction, neighborPos, state);
    }

    // Positions are already turned while processing, but states only turn when they're placed.
    private static Direction toWorld(Direction direction, StructurePlaceSettings settings) {
        return settings.getRotation().rotate(settings.getMirror().mirror(direction));
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ASProcessors.REMOVE_UNSUPPORTED.get();
    }
}
