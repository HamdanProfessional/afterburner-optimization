package com.afterburner.loader.content.block;

import com.afterburner.loader.content.BlockSlot;
import com.afterburner.loader.content.ContentRegistration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public class SlotMachineBlock extends SlotBlock implements EntityBlock {
    protected SlotMachineBlock(final BlockSlot slot, final Properties properties) {
        super(slot, properties);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(final BlockPos worldPosition, final BlockState blockState) {
        return new MachineBlockEntity(worldPosition, blockState);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(final Level level, final BlockState blockState,
                                                                           final BlockEntityType<T> type) {
        if (level.isClientSide() || type != ContentRegistration.machineType()) {
            return null;
        }
        final BlockEntityTicker<MachineBlockEntity> ticker = MachineBlockEntity::serverTick;
        return (BlockEntityTicker<T>) ticker;
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos,
                                               final Player player, final BlockHitResult hitResult) {
        final InteractionResult result = BlockLogic.useWithoutItem(slot, state, level, pos, player, hitResult);
        if (result != null && result != InteractionResult.PASS) {
            return result;
        }
        if (slot.spec().inventorySize > 0 && level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            if (!level.isClientSide()) {
                player.openMenu(machine);
            }
            return InteractionResult.SUCCESS;
        }
        return result != null ? result : InteractionResult.PASS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(final BlockState state) {
        return BlockLogic.hasComparator(slot) || slot.spec().inventorySize > 0;
    }

    @Override
    protected int getAnalogOutputSignal(final BlockState state, final Level level, final BlockPos pos,
                                        final Direction direction) {
        if (BlockLogic.hasComparator(slot)) {
            return BlockLogic.comparator(slot, state, level, pos);
        }
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
