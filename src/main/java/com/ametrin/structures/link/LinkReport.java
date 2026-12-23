package com.ametrin.structures.link;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.util.List;
import java.util.Optional;

/// The result of the last check, sent to clients.
///
/// @param status       empty when unlinked, not checked yet or when there's a problem
/// @param sizeDiffers  whether the build and the resources have different sizes
/// @param blocks       some of the blocks that differ between them, relative to the corner
/// @param blockCount   how many differ in total
/// @param readOnly     why the build can't be pushed, empty when it can
/// @param hidden       whether the world has a saved copy that the game loads instead of the resources
public record LinkReport(Optional<LinkStatus> status, Optional<Component> problem, boolean sizeDiffers, List<BlockPos> blocks, int blockCount, int entityCount, boolean hidden, Optional<Component> readOnly) {
    private static final int MAX_BLOCKS = 256;

    public static final LinkReport NONE = new LinkReport(Optional.empty(), Optional.empty(), false, List.of(), 0, 0, false, Optional.empty());

    static final Codec<LinkReport> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    LinkStatus.CODEC.optionalFieldOf("status").forGetter(LinkReport::status),
                    ComponentSerialization.CODEC.optionalFieldOf("problem").forGetter(LinkReport::problem),
                    Codec.BOOL.fieldOf("size_differs").forGetter(LinkReport::sizeDiffers),
                    BlockPos.CODEC.listOf().fieldOf("blocks").forGetter(LinkReport::blocks),
                    Codec.INT.fieldOf("block_count").forGetter(LinkReport::blockCount),
                    Codec.INT.fieldOf("entity_count").forGetter(LinkReport::entityCount),
                    Codec.BOOL.fieldOf("hidden").forGetter(LinkReport::hidden),
                    ComponentSerialization.CODEC.optionalFieldOf("read_only").forGetter(LinkReport::readOnly))
            .apply(instance, LinkReport::new));

    static LinkReport problem(Component problem) {
        return new LinkReport(Optional.empty(), Optional.of(problem), false, List.of(), 0, 0, false, Optional.empty());
    }

    static LinkReport of(LinkStatus status, TemplateDifference difference, boolean hidden, Optional<Component> readOnly) {
        var blocks = difference.blocks();
        return new LinkReport(Optional.of(status), Optional.empty(), difference.size(), blocks.subList(0, Math.min(MAX_BLOCKS, blocks.size())), blocks.size(), difference.entities(), hidden, readOnly);
    }
}
