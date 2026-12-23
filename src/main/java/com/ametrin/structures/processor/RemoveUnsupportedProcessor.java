package com.ametrin.structures.processor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;

/// Support comes from the template's own blocks first, then from the world.
public final class RemoveUnsupportedProcessor implements StructureProcessor {
    public static final RemoveUnsupportedProcessor INSTANCE = new RemoveUnsupportedProcessor();
    public static final MapCodec<RemoveUnsupportedProcessor> CODEC = MapCodec.unit(INSTANCE);

    private RemoveUnsupportedProcessor() {}

    // Structures place one chunk at a time, so finalizeProcessing doesn't get the template's blocks beyond the chunk border. Those are looked up here instead.
    @Override
    public StructureTemplate.StructureBlockInfo process(
            LevelReader level,
            BlockPos targetPosition,
            BlockPos referencePos,
            StructureTemplate.StructureBlockInfo original,
            StructureTemplate.StructureBlockInfo current,
            StructurePlaceSettings settings,
            @Nullable StructureTemplate template) {
        var chunkBox = settings.getBoundingBox();
        if (chunkBox == null || !chunkBox.isInside(current.pos())) {
            return current;
        }
        return removeFaces(current, direction -> {
            var worldDirection = toWorld(direction, settings);
            var neighborPos = current.pos().relative(worldDirection);
            if (chunkBox.isInside(neighborPos)) {
                return false;
            }
            var neighbor = template == null ? null : processedState(level, targetPosition, referencePos, original.pos().relative(direction), neighborPos, settings, template);
            return !supports(level, worldDirection, neighborPos, neighbor, settings);
        });
    }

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
            result.add(removeFaces(info, direction -> {
                var worldDirection = toWorld(direction, settings);
                var neighborPos = info.pos().relative(worldDirection);
                return (chunkBox == null || chunkBox.isInside(neighborPos)) && !supports(level, worldDirection, neighborPos, placed.get(neighborPos), settings);
            }));
        }
        return result;
    }

    private static StructureTemplate.StructureBlockInfo removeFaces(StructureTemplate.StructureBlockInfo info, Predicate<Direction> unsupported) {
        if (!(info.state().getBlock() instanceof MultifaceBlock)) {
            return info;
        }
        var state = info.state();
        for (var direction : Direction.values()) {
            if (MultifaceBlock.hasFace(state, direction) && unsupported.test(direction)) {
                state = state.setValue(MultifaceBlock.getFaceProperty(direction), false);
            }
        }
        return MultifaceBlock.availableFaces(state).isEmpty()
                ? new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null)
                : new StructureTemplate.StructureBlockInfo(info.pos(), state, info.nbt());
    }

    /// The state the template places at `templatePos`, or null when it places nothing there.
    private static @Nullable BlockState processedState(LevelReader level, BlockPos targetPosition, BlockPos referencePos, BlockPos templatePos, BlockPos pos, StructurePlaceSettings settings, StructureTemplate template) {
        var original = settings.getRandomPalette(template.palettes, targetPosition).blocks().stream().filter(info -> info.pos().equals(templatePos)).findFirst().orElse(null);
        if (original == null) {
            return null;
        }
        var processed = new StructureTemplate.StructureBlockInfo(pos, original.state(), original.nbt() == null ? null : original.nbt().copy());
        for (var processor : settings.getProcessors()) {
            processed = processor.process(level, targetPosition, referencePos, original, processed, settings, template);
            if (processed == null) {
                return null;
            }
        }
        return processed.state();
    }

    /// @param neighbor the state the template places there, not turned yet, or null for the world's
    private static boolean supports(LevelReader level, Direction direction, BlockPos neighborPos, @Nullable BlockState neighbor, StructurePlaceSettings settings) {
        var state = neighbor == null ? level.getBlockState(neighborPos) : neighbor.mirror(settings.getMirror()).rotate(settings.getRotation());
        return MultifaceBlock.canAttachTo(level, direction, neighborPos, state);
    }

    // Positions are already turned while processing, but states only turn when they're placed.
    private static Direction toWorld(Direction direction, StructurePlaceSettings settings) {
        return settings.getRotation().rotate(settings.getMirror().mirror(direction));
    }

    @Override
    public MapCodec<RemoveUnsupportedProcessor> codec() {
        return CODEC;
    }
}
