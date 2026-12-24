package com.ametrin.structures.client;

import com.ametrin.structures.AmetrinStructures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.data.worldgen.Pools;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/// Name tags like fixtures have, above structure blocks and jigsaws. They show the template name, a data block's metadata or the jigsaw's pool.
/// Only players who can see a structure block's bounding box see them.
@EventBusSubscriber(value = Dist.CLIENT)
final class VanillaBlockNameTags {
    private static final ContextKey<List<PlacedTag>> TAGS = new ContextKey<>(Identifier.fromNamespaceAndPath(AmetrinStructures.MOD_ID, "vanilla_block_name_tags"));
    private static final int STRUCTURE_BLOCK_DISTANCE = 96;
    private static final int JIGSAW_DISTANCE = 64;
    // Long names reach past their block, so they stay visible for a bit after it leaves the screen.
    private static final int CULLING_MARGIN = 4;

    private VanillaBlockNameTags() {}

    @SubscribeEvent
    static void extract(ExtractLevelRenderStateEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !player.canUseGameMasterBlocks() && !player.isSpectator()) {
            return;
        }
        var tags = new ArrayList<PlacedTag>();
        if (ASClientConfig.STRUCTURE_BLOCK_NAME_TAGS.getAsBoolean()) {
            extract(event, StructureBlockEntity.class, Items.STRUCTURE_BLOCK, STRUCTURE_BLOCK_DISTANCE, VanillaBlockNameTags::name, tags);
        }
        if (ASClientConfig.JIGSAW_NAME_TAGS.getAsBoolean()) {
            extract(event, JigsawBlockEntity.class, Items.JIGSAW, JIGSAW_DISTANCE, VanillaBlockNameTags::pool, tags);
        }
        if (!tags.isEmpty()) {
            event.getRenderState().setRenderData(TAGS, tags);
        }
    }

    private static <T extends BlockEntity> void extract(ExtractLevelRenderStateEvent event, Class<T> type, Item item, int distance, Function<T, @Nullable Component> name, List<PlacedTag> tags) {
        Consumer<BlockEntity> addTag = blockEntity -> {
            var tag = BlockNameTag.of(blockEntity, item, () -> name.apply(type.cast(blockEntity)));
            if (tag != null) {
                tags.add(new PlacedTag(blockEntity.getBlockPos(), tag));
            }
        };
        var minecraft = Minecraft.getInstance();
        if (minecraft.player.isHolding(item)) {
            var camera = event.getCamera().position();
            forEachNear(event.getLevel(), camera, distance, blockEntity -> {
                if (type.isInstance(blockEntity) && blockEntity.getBlockPos().closerToCenterThan(camera, distance) && event.getFrustum().isVisible(new AABB(blockEntity.getBlockPos()).inflate(CULLING_MARGIN))) {
                    addTag.accept(blockEntity);
                }
            });
        } else if (minecraft.hitResult instanceof BlockHitResult hit && event.getLevel().getBlockEntity(hit.getBlockPos()) instanceof BlockEntity blockEntity && type.isInstance(blockEntity)) {
            addTag.accept(blockEntity);
        }
    }

    // LevelExtractor#iterateVisibleBlockEntities visits structure blocks twice, and with Sodium it leaves out jigsaws, which have no renderer.
    private static void forEachNear(ClientLevel level, Vec3 center, int distance, Consumer<BlockEntity> action) {
        int maxX = SectionPos.blockToSectionCoord(center.x + distance);
        int maxZ = SectionPos.blockToSectionCoord(center.z + distance);
        for (int x = SectionPos.blockToSectionCoord(center.x - distance); x <= maxX; x++) {
            for (int z = SectionPos.blockToSectionCoord(center.z - distance); z <= maxZ; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk != null) {
                    chunk.getBlockEntities().values().forEach(action);
                }
            }
        }
    }

    private static @Nullable Component name(StructureBlockEntity structureBlock) {
        var text = structureBlock.getMode() == StructureMode.DATA ? structureBlock.getMetaData() : structureBlock.getStructureName();
        return text.isEmpty() ? null : Component.literal(text);
    }

    private static @Nullable Component pool(JigsawBlockEntity jigsaw) {
        return jigsaw.getPool().equals(Pools.EMPTY) ? null : Component.literal(jigsaw.getPool().identifier().toString());
    }

    @SubscribeEvent
    static void submit(SubmitCustomGeometryEvent event) {
        var tags = event.getLevelRenderState().getRenderData(TAGS);
        if (tags == null) {
            return;
        }
        var camera = event.getLevelRenderState().cameraRenderState;
        var poseStack = event.getPoseStack();
        for (var placed : tags) {
            poseStack.pushPose();
            poseStack.translate(placed.pos.getX() - camera.pos.x, placed.pos.getY() - camera.pos.y, placed.pos.getZ() - camera.pos.z);
            placed.tag.submit(poseStack, event.getSubmitNodeCollector(), camera);
            poseStack.popPose();
        }
    }

    private record PlacedTag(BlockPos pos, BlockNameTag tag) {}
}
