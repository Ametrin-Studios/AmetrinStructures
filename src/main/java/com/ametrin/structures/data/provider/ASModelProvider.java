package com.ametrin.structures.data.provider;

import com.ametrin.structures.AmetrinStructures;
import com.ametrin.structures.fixture.FixtureBlock;
import com.ametrin.structures.link.TemplateLinkBlock;
import com.ametrin.structures.registry.ASBlocks;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ModelProvider;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.Block;

public class ASModelProvider extends ModelProvider {
    public ASModelProvider(PackOutput output) {
        super(output, AmetrinStructures.MOD_ID);
    }

    @Override
    protected void registerModels(BlockModelGenerators blockModels, ItemModelGenerators itemModels) {
        trivialCube(blockModels, ASBlocks.FOAM.get());
        donateModelTo(blockModels, ASBlocks.FOAM.get(), ASBlocks.FOAM_SPREADER.get());
        fixture(blockModels);
        templateLink(blockModels);
    }

    public static void donateModelTo(BlockModelGenerators blockModels, Block donor, Block copyTo) {
        var donorModelLocation = ModelLocationUtils.getModelLocation(donor);
        blockModels.blockStateOutput.accept(BlockModelGenerators.createSimpleBlock(copyTo, BlockModelGenerators.plainVariant(donorModelLocation)));
    }

    private static void trivialCube(BlockModelGenerators blockModels, Block block) {
        blockModels.createTrivialCube(block);
        blockModels.registerSimpleItemModel(block, ModelLocationUtils.getModelLocation(block));
    }

    private static void fixture(BlockModelGenerators blockModels) {
        var block = ASBlocks.FIXTURE.get();
        var front = TextureMapping.getBlockTexture(block, "_front");
        var side = TextureMapping.getBlockTexture(block, "_side");
        var textures = new TextureMapping()
                .put(TextureSlot.PARTICLE, front)
                .put(TextureSlot.NORTH, front)
                .put(TextureSlot.SOUTH, TextureMapping.getBlockTexture(block, "_back"))
                // Shows the horizontal facing of fixtures that point up or down.
                .put(TextureSlot.UP, TextureMapping.getBlockTexture(block, "_top"))
                .put(TextureSlot.DOWN, side)
                .put(TextureSlot.WEST, side)
                .put(TextureSlot.EAST, side);

        var model = ModelTemplates.CUBE_DIRECTIONAL.create(block, textures, blockModels.modelOutput);

        blockModels.blockStateOutput.accept(MultiVariantGenerator.dispatch(block, BlockModelGenerators.plainVariant(model))
                .with(PropertyDispatch.modify(FixtureBlock.ORIENTATION).generate(BlockModelGenerators::applyRotation))
        );

        blockModels.registerSimpleItemModel(block, model);
    }

    private static void templateLink(BlockModelGenerators blockModels) {
        var block = ASBlocks.TEMPLATE_LINK.get();
        var linked = ModelTemplates.CUBE_ALL.create(block, TextureMapping.cube(block), blockModels.modelOutput);
        var unlinked = ModelTemplates.CUBE_ALL.createWithSuffix(block, "_unlinked", TextureMapping.cube(TextureMapping.getBlockTexture(block, "_unlinked")), blockModels.modelOutput);
        blockModels.blockStateOutput.accept(MultiVariantGenerator.dispatch(block)
                .with(BlockModelGenerators.createBooleanModelDispatch(TemplateLinkBlock.LINKED, BlockModelGenerators.plainVariant(linked), BlockModelGenerators.plainVariant(unlinked))));
        blockModels.registerSimpleItemModel(block, linked);
    }
}
