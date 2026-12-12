package com.afterburner.loader.content.block;

import com.afterburner.loader.api.content.BlockBehaviors;
import com.afterburner.loader.api.content.MachineData;
import com.afterburner.loader.content.BlockSlot;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.HotCalls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

import java.util.List;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class MachineBlockEntity extends BaseContainerBlockEntity implements MachineData, WorldlyContainer {
    public static final int CAPACITY = 54;

    private NonNullList<ItemStack> items = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);
    private CompoundTag data = new CompoundTag();

    public MachineBlockEntity(final BlockPos pos, final BlockState state) {
        super(ContentRegistration.machineType(), pos, state);
    }

    public static void serverTick(final Level level, final BlockPos pos, final BlockState state,
                                  final MachineBlockEntity machine) {
        if (!(level instanceof ServerLevel serverLevel) || !(state.getBlock() instanceof SlotBlockAccess access)) {
            return;
        }
        final BlockSlot slot = access.slot();
        final BlockBehaviors.MachineTick callback = slot.behaviors().onMachineTick;
        if (callback == null) {
            return;
        }
        final int interval = Math.max(1, slot.spec().tickInterval);
        if (interval > 1 && Math.floorMod(level.getGameTime() + pos.hashCode(), interval) != 0) {
            return;
        }
        try {
            callback.tick(serverLevel, pos, state, machine);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onMachineTick", t);
        }
    }

    private BlockSlot slot() {
        return getBlockState().getBlock() instanceof SlotBlockAccess access ? access.slot() : null;
    }

    private int rows() {
        final BlockSlot slot = slot();
        final int size = slot != null ? slot.spec().inventorySize : 0;
        return Math.max(1, Math.min(6, (size + 8) / 9));
    }

    @Override
    public BlockPos pos() {
        return getBlockPos();
    }

    @Override
    public Level level() {
        return getLevel();
    }

    @Override
    public CompoundTag data() {
        return data;
    }

    @Override
    public Container inventory() {
        return this;
    }

    @Override
    public void markDirty() {
        setChanged();
    }

    @Override
    public boolean isActive() {
        return SlotBlockProperties.isActive(getBlockState());
    }

    @Override
    public void setActive(final boolean active) {
        final BlockState state = getBlockState();
        if (level != null && state.hasProperty(SlotBlockProperties.ACTIVE)
                && state.getValue(SlotBlockProperties.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(SlotBlockProperties.ACTIVE, active), 3);
        }
    }

    @Override
    public int getContainerSize() {
        return rows() * 9;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(final NonNullList<ItemStack> newItems) {
        final NonNullList<ItemStack> resized = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(CAPACITY, newItems.size()); i++) {
            resized.set(i, newItems.get(i));
        }
        this.items = resized;
    }

    @Override
    public int[] getSlotsForFace(final Direction side) {
        final BlockSlot slot = slot();
        final int size = Math.min(getContainerSize(), slot != null ? slot.spec().inventorySize : 0);
        final int[] slots = new int[Math.max(0, size)];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = i;
        }
        return slots;
    }

    private boolean isOutput(final int index) {
        final BlockSlot slot = slot();
        final List<Integer> outputs = slot != null ? slot.spec().outputSlots : List.of();
        return outputs.contains(index);
    }

    private boolean hasOutputs() {
        final BlockSlot slot = slot();
        return slot != null && !slot.spec().outputSlots.isEmpty();
    }

    @Override
    public boolean canPlaceItemThroughFace(final int index, final ItemStack stack, final @Nullable Direction side) {
        return !isOutput(index) && canPlaceItem(index, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(final int index, final ItemStack stack, final Direction side) {
        return !hasOutputs() || isOutput(index);
    }

    private LazyOptional<IItemHandler> automationHandler = LazyOptional.of(() -> new SidedInvWrapper(this, Direction.UP));

    @Override
    public <T> LazyOptional<T> getCapability(final Capability<T> capability, final @Nullable Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER && side != null && !this.remove) {
            return automationHandler.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        automationHandler.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        automationHandler = LazyOptional.of(() -> new SidedInvWrapper(this, Direction.UP));
    }

    @Override
    protected Component getDefaultName() {
        final BlockSlot slot = slot();
        return slot != null ? BlockLogic.name(slot) : Component.literal("Machine");
    }

    @Override
    protected AbstractContainerMenu createMenu(final int containerId, final Inventory inventory) {
        final int rows = rows();
        final MenuType<ChestMenu> type = switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
        return new ChestMenu(type, containerId, inventory, this, rows);
    }

    @Override
    protected void loadAdditional(final ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        data = input.read("hot_data", CompoundTag.CODEC).orElseGet(CompoundTag::new);
    }

    @Override
    protected void saveAdditional(final ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        if (!data.isEmpty()) {
            output.store("hot_data", CompoundTag.CODEC, data);
        }
    }
}
