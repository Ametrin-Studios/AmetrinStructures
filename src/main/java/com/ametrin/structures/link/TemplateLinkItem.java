package com.ametrin.structures.link;

import com.ametrin.structures.registry.ASBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.properties.StructureMode;

import java.util.Optional;

/// Turns a structure block in save mode into a link when used on it while sneaking.
public class TemplateLinkItem extends GameMasterBlockItem {
    public static final class Keys {
        public static final String CONVERTED = "block.ametrin_structures.template_link.converted";
        public static final String NOT_SAVING = "block.ametrin_structures.template_link.not_saving";
        public static final String UNNAMED = "block.ametrin_structures.template_link.unnamed";
        public static final String ROTATED = "block.ametrin_structures.template_link.rotated";
        public static final String NO_BOX = "block.ametrin_structures.template_link.no_box";

        private Keys() {}
    }

    public TemplateLinkItem(Block block, Item.Properties properties) {
        super(block, properties);
    }

    // Without sneaking, the structure block opens its screen before this is called.
    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || !player.canUseGameMasterBlocks() || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof StructureBlockEntity structureBlock)) {
            return super.useOn(context);
        }
        if (context.getLevel() instanceof ServerLevel level) {
            var problem = problem(structureBlock);
            if (problem.isPresent()) {
                player.sendOverlayMessage(Component.translatable(problem.get()).withStyle(ChatFormatting.RED));
            } else {
                var id = structureBlock.getStructureName();
                convert(level, structureBlock).check(level, TemplateResources.project());
                player.sendOverlayMessage(Component.translatable(Keys.CONVERTED, id));
            }
        }
        return InteractionResult.SUCCESS;
    }

    /// The translation key of why it can't be converted.
    static Optional<String> problem(StructureBlockEntity structureBlock) {
        if (structureBlock.getMode() != StructureMode.SAVE) {
            return Optional.of(Keys.NOT_SAVING);
        }
        if (!structureBlock.hasStructureName()) {
            return Optional.of(Keys.UNNAMED);
        }
        if (structureBlock.getRotation() != Rotation.NONE || structureBlock.getMirror() != Mirror.NONE) {
            return Optional.of(Keys.ROTATED);
        }
        return TemplateContent.isEmpty(structureBlock.getStructureSize()) ? Optional.of(Keys.NO_BOX) : Optional.empty();
    }

    static TemplateLinkBlockEntity convert(ServerLevel level, StructureBlockEntity structureBlock) {
        var pos = structureBlock.getBlockPos();
        level.setBlockAndUpdate(pos, ASBlocks.TEMPLATE_LINK.get().defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof TemplateLinkBlockEntity link)) {
            throw new IllegalStateException("The template link wasn't placed at " + pos.toShortString());
        }
        link.configure(new LinkSettings(true, structureBlock.getStructureName(), structureBlock.getStructurePos(), structureBlock.getStructureSize(), !structureBlock.isIgnoreEntities()));
        return link;
    }
}
