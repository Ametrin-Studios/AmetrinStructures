package com.ametrin.structures.data.provider;

import com.ametrin.structures.registry.ASTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.BlockItemTagsProvider;
import net.minecraft.references.ItemIds;
import net.neoforged.neoforge.common.data.ItemTagsProvider;

import java.util.concurrent.CompletableFuture;

public class ASItemTagsProvider extends ItemTagsProvider {
    public ASItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider) {
        super(output, lookupProvider);
    }

    @Override
    protected void addTags(HolderLookup.Provider lookupProvider) {
        new ASBlockItemTagsProvider(tags -> BlockItemTagsProvider.wrapForItems(tag(tags.item()))).run();
        tag(ASTags.Items.FOAM_DISSOLVER).add(ItemIds.AMETHYST_SHARD);
        tag(ASTags.Items.FOAM_INTERACTABLE)
                .addTag(ASTags.BlockItems.FOAM.item())
                .addTag(ASTags.Items.FOAM_DISSOLVER);
    }
}
