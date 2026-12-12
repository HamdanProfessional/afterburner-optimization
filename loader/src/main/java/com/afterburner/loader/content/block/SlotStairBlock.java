package com.afterburner.loader.content.block;

import com.afterburner.loader.content.BlockSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public class SlotStairBlock extends StairBlock implements SlotBlockAccess {
    private final BlockSlot slot;

    protected SlotStairBlock(final BlockSlot slot, final Properties properties) {
        super(Blocks.STONE.defaultBlockState(), properties);
        this.slot = slot;
    }

    @Override
    public BlockSlot slot() {
        return slot;
    }

    @Override
    public float getExplosionResistance() {
        return explosionResistance;
    }

    @Override
    public MutableComponent getName() {
        return BlockLogic.name(slot);
    }

    @Override
    protected boolean skipRendering(final BlockState state, final BlockState neighborState, final Direction direction) {
        return BlockLogic.skipRendering(slot, state, neighborState) || super.skipRendering(state, neighborState, direction);
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos,
                                               final Player player, final BlockHitResult hitResult) {
        final InteractionResult result = BlockLogic.useWithoutItem(slot, state, level, pos, player, hitResult);
        return result != null ? result : super.useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    protected InteractionResult useItemOn(final ItemStack itemStack, final BlockState state, final Level level,
                                          final BlockPos pos, final Player player, final InteractionHand hand,
                                          final BlockHitResult hitResult) {
        final InteractionResult result = BlockLogic.useItemOn(slot, itemStack, state, level, pos, player, hand, hitResult);
        return result != null ? result : super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected void attack(final BlockState state, final Level level, final BlockPos pos, final Player player) {
        BlockLogic.attack(slot, state, level, pos, player);
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state, final @Nullable LivingEntity by,
                            final ItemStack itemStack) {
        super.setPlacedBy(level, pos, state, by, itemStack);
        BlockLogic.placed(slot, level, pos, state, by, itemStack);
    }

    @Override
    public void playerDestroy(final ServerLevel level, final ServerPlayer player, final BlockPos pos, final BlockState state,
                              final @Nullable BlockEntity blockEntity, final ItemStack destroyedWith) {
        super.playerDestroy(level, player, pos, state, blockEntity, destroyedWith);
        BlockLogic.broken(slot, level, pos, state, player, destroyedWith);
    }

    @Override
    public void stepOn(final Level level, final BlockPos pos, final BlockState onState, final Entity entity) {
        BlockLogic.stepOn(slot, level, pos, onState, entity);
        super.stepOn(level, pos, onState, entity);
    }

    @Override
    protected void entityInside(final BlockState state, final Level level, final BlockPos pos, final Entity entity,
                                final InsideBlockEffectApplier effectApplier, final boolean isPrecise) {
        BlockLogic.entityInside(slot, state, level, pos, entity);
    }

    @Override
    public void fallOn(final Level level, final BlockState state, final BlockPos pos, final Entity entity,
                       final double fallDistance) {
        if (!BlockLogic.fallOn(slot, level, state, pos, entity, fallDistance)) {
            super.fallOn(level, state, pos, entity, fallDistance);
        }
    }

    @Override
    protected void neighborChanged(final BlockState state, final Level level, final BlockPos pos, final Block block,
                                   final @Nullable Orientation orientation, final boolean movedByPiston) {
        BlockLogic.neighborChanged(slot, state, level, pos);
    }

    @Override
    protected boolean isRandomlyTicking(final BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        BlockLogic.tick(slot, slot.behaviors().onRandomTick, "onRandomTick", state, level, pos, random);
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        super.tick(state, level, pos, random);
        BlockLogic.tick(slot, slot.behaviors().onScheduledTick, "onScheduledTick", state, level, pos, random);
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        BlockLogic.tick(slot, slot.behaviors().onAnimateTick, "onAnimateTick", state, level, pos, random);
    }

    @Override
    protected boolean isSignalSource(final BlockState state) {
        return BlockLogic.isSignalSource(slot);
    }

    @Override
    protected int getSignal(final BlockState state, final BlockGetter level, final BlockPos pos, final Direction direction) {
        return BlockLogic.signal(slot, state, level, pos, direction);
    }

    @Override
    protected boolean hasAnalogOutputSignal(final BlockState state) {
        return BlockLogic.hasComparator(slot);
    }

    @Override
    protected int getAnalogOutputSignal(final BlockState state, final Level level, final BlockPos pos,
                                        final Direction direction) {
        return BlockLogic.comparator(slot, state, level, pos);
    }

    @Override
    protected void onProjectileHit(final Level level, final BlockState state, final BlockHitResult blockHit,
                                   final Projectile projectile) {
        BlockLogic.projectileHit(slot, level, state, blockHit, projectile);
    }

    @Override
    public int getExpDrop(final BlockState state, final LevelReader level, final RandomSource randomSource,
                          final BlockPos pos, final int fortuneLevel, final int silkTouchLevel) {
        return BlockLogic.experience(slot, randomSource, silkTouchLevel);
    }

    @Override
    protected ItemStack getCloneItemStack(final LevelReader level, final BlockPos pos, final BlockState state,
                                          final boolean includeData) {
        return slot.spec().hasItem ? super.getCloneItemStack(level, pos, state, includeData) : ItemStack.EMPTY;
    }

    @Override
    public int getFlammability(final BlockState state, final BlockGetter level, final BlockPos pos, final Direction direction) {
        return slot.spec().flammability;
    }

    @Override
    public int getFireSpreadSpeed(final BlockState state, final BlockGetter level, final BlockPos pos,
                                  final Direction direction) {
        return slot.spec().fireSpread;
    }
}
