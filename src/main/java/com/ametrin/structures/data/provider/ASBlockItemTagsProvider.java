package com.ametrin.structures.data.provider;

import com.ametrin.structures.registry.ASBlocks;
import com.ametrin.structures.registry.ASItems;
import com.ametrin.structures.registry.ASTags;
import net.minecraft.data.tags.BlockItemTagsProvider;
import net.minecraft.references.BlockItemId;
import net.minecraft.tags.BlockItemTagId;

import java.util.function.Function;

public final class ASBlockItemTagsProvider extends BlockItemTagsProvider {
    ASBlockItemTagsProvider(Function<BlockItemTagId, CombinedAppender> tagSupplier) {
        super(tagSupplier);
    }

    @Override
    protected void run() {
        tag(ASTags.BlockItems.FOAM).add(new BlockItemId(ASBlocks.FOAM.key(), ASItems.FOAM.key()));
    }
}
