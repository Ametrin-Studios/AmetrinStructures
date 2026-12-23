package com.ametrin.structures.link;

import com.ametrin.structures.client.TemplateLinkScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/// Keeps a build in a world in sync with its template in the project's resources, in both directions. Without a project it can only pull.
public class TemplateLinkBlock extends BaseEntityBlock implements GameMasterBlock {
    /// An unlinked build is neither checked nor changed.
    public static final BooleanProperty LINKED = BooleanProperty.create("linked");

    public TemplateLinkBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LINKED, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LINKED);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TemplateLinkBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TemplateLinkBlockEntity link) || !player.canUseGameMasterBlocks()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel) {
            link.check(serverLevel, TemplateResources.project());
        } else {
            TemplateLinkScreen.open(link);
        }
        return InteractionResult.SUCCESS;
    }
}
