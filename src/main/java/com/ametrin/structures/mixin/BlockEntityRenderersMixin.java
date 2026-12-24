package com.ametrin.structures.mixin;

import com.ametrin.structures.client.ASClientConfig;
import com.ametrin.structures.client.JigsawRenderer;
import com.ametrin.structures.client.StructureBlockRenderer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityWithBoundingBoxRenderState;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/// Adds name tags to structure blocks and jigsaws.
// The renderer registry rejects a second entry for a block entity and fills before the client config loads.
@Mixin(BlockEntityRenderers.class)
public class BlockEntityRenderersMixin {
    @ModifyExpressionValue(method = "createEntityRenderers", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;getValue(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;"))
    private static @Nullable Object ametrin$addNameTags(@Nullable Object provider, @Local BlockEntityType<?> type) {
        if (type == BlockEntityTypes.STRUCTURE_BLOCK && ASClientConfig.STRUCTURE_BLOCK_NAME_TAGS.getAsBoolean()) {
            return (BlockEntityRendererProvider<StructureBlockEntity, BlockEntityWithBoundingBoxRenderState>) _ -> new StructureBlockRenderer();
        }
        if (type == BlockEntityTypes.JIGSAW && ASClientConfig.JIGSAW_NAME_TAGS.getAsBoolean()) {
            return (BlockEntityRendererProvider<JigsawBlockEntity, JigsawRenderer.State>) JigsawRenderer::new;
        }
        return provider;
    }
}
