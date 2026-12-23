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
import net.minecraft.world.level.block.Blocks;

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
        var frontTexture = TextureMapping.getBlockTexture(Blocks.STRUCTURE_BLOCK);
        var sideTexture = TextureMapping.getBlockTexture(Blocks.JIGSAW, "_side");
        var textures = new TextureMapping()
                .put(TextureSlot.PARTICLE, frontTexture)
                .put(TextureSlot.NORTH, frontTexture)
                .put(TextureSlot.SOUTH, frontTexture)
                .put(TextureSlot.UP, sideTexture)
                .put(TextureSlot.DOWN, sideTexture)
                .put(TextureSlot.WEST, sideTexture)
                .put(TextureSlot.EAST, sideTexture);

        var model = ModelTemplates.CUBE_DIRECTIONAL.create(block, textures, blockModels.modelOutput);

        blockModels.blockStateOutput.accept(MultiVariantGenerator.dispatch(block, BlockModelGenerators.plainVariant(model))
                .with(PropertyDispatch.modify(FixtureBlock.ORIENTATION).generate(BlockModelGenerators::applyRotation))
        );

        blockModels.registerSimpleItemModel(block, model);
    }

    private static void templateLink(BlockModelGenerators blockModels) {
        var block = ASBlocks.TEMPLATE_LINK.get();
        var side = TextureMapping.getBlockTexture(Blocks.STRUCTURE_BLOCK);
        var linked = ModelTemplates.CUBE_COLUMN.create(block, TextureMapping.column(side, TextureMapping.getBlockTexture(Blocks.JIGSAW, "_lock")), blockModels.modelOutput);
        var unlinked = ModelTemplates.CUBE_COLUMN.createWithSuffix(block, "_unlinked", TextureMapping.column(side, TextureMapping.getBlockTexture(Blocks.JIGSAW, "_bottom")), blockModels.modelOutput);
        blockModels.blockStateOutput.accept(MultiVariantGenerator.dispatch(block)
                .with(BlockModelGenerators.createBooleanModelDispatch(TemplateLinkBlock.LINKED, BlockModelGenerators.plainVariant(linked), BlockModelGenerators.plainVariant(unlinked))));
        blockModels.registerSimpleItemModel(block, linked);
    }
}
