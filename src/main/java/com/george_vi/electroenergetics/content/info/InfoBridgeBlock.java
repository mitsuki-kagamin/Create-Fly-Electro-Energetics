package com.george_vi.electroenergetics.content.info;

import com.zurrtum.create.foundation.block.IBE;
import com.george_vi.electroenergetics.CEEBlockEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Информационный мост: периферия CC (адаптер к машинам Create + сеть данных). */
public class InfoBridgeBlock extends Block implements IBE<InfoBridgeBlockEntity> {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public InfoBridgeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public Class<InfoBridgeBlockEntity> getBlockEntityClass() {
        return InfoBridgeBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends InfoBridgeBlockEntity> getBlockEntityType() {
        return CEEBlockEntityTypes.INFO_BRIDGE.get();
    }
}
