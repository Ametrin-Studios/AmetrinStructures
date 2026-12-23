package com.ametrin.structures.link;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;

import java.util.Arrays;
import java.util.function.IntPredicate;

/// What the screen edits.
///
/// @param template the template's id, or blank
/// @param offset   from the block to the build's corner with the lowest coordinates
public record LinkSettings(boolean linked, String template, BlockPos offset, Vec3i size, boolean includeEntities) {
    public static final int MAX_OFFSET = 64;
    // A check reads the whole build in one tick, which takes about 200 ms for 64 blocks along each axis.
    public static final int MAX_SIZE = 64;

    public static final Codec<LinkSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Codec.BOOL.fieldOf("linked").forGetter(LinkSettings::linked),
                    Codec.STRING.fieldOf("template").forGetter(LinkSettings::template),
                    BlockPos.CODEC.fieldOf("offset").forGetter(LinkSettings::offset),
                    Vec3i.CODEC.fieldOf("size").forGetter(LinkSettings::size),
                    Codec.BOOL.fieldOf("include_entities").forGetter(LinkSettings::includeEntities))
            .apply(instance, LinkSettings::new));

    public static boolean isValidOffset(int offset) {
        return Math.abs(offset) <= MAX_OFFSET;
    }

    public static boolean isValidSize(int size) {
        return size >= 0 && size <= MAX_SIZE;
    }

    /// Whether a player may change `current` to these. A pulled template can be bigger than what they may enter, so values that stay the same are fine.
    boolean canReplace(LinkSettings current) {
        return canReplace(offset, current.offset, LinkSettings::isValidOffset) && canReplace(size, current.size, LinkSettings::isValidSize);
    }

    private static boolean canReplace(Vec3i values, Vec3i current, IntPredicate valid) {
        return Arrays.stream(Direction.Axis.values()).allMatch(axis -> values.get(axis) == current.get(axis) || valid.test(values.get(axis)));
    }
}
