package com.ametrin.structures.link;

import net.minecraft.core.BlockPos;

import java.util.List;

/// @param blocks   relative to the template's corner, sorted
/// @param entities how many entities only one of the two has, or both with different data
record TemplateDifference(boolean size, List<BlockPos> blocks, int entities) {
    static final TemplateDifference NONE = new TemplateDifference(false, List.of(), 0);

    boolean isEmpty() {
        return !size && blocks.isEmpty() && entities == 0;
    }
}
