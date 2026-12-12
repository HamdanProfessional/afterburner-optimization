package com.afterburner.loader.api.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class BlockBehaviors {
    public UseWithoutItem onUse;
    public UseWithItem onUseWithItem;
    public Attack onAttack;
    public Placed onPlaced;
    public Broken onBroken;
    public StepOn onStepOn;
    public EntityInside onEntityInside;
    public FallOn onFallOn;
    public NeighborChanged onNeighborChanged;
    public Tick onRandomTick;
    public Tick onScheduledTick;
    public Tick onAnimateTick;
    public Signal signal;
    public Comparator comparator;
    public ProjectileHit onProjectileHit;
    public MachineTick onMachineTick;

    public BlockBehaviors() {}

    @FunctionalInterface
    public interface UseWithoutItem {
        InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit);
    }

    @FunctionalInterface
    public interface UseWithItem {
        InteractionResult use(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                              InteractionHand hand, BlockHitResult hit);
    }

    @FunctionalInterface
    public interface Attack {
        void attack(BlockState state, Level level, BlockPos pos, Player player);
    }

    @FunctionalInterface
    public interface Placed {
        void placed(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack);
    }

    @FunctionalInterface
    public interface Broken {
        void broken(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player, ItemStack tool);
    }

    @FunctionalInterface
    public interface StepOn {
        void stepOn(Level level, BlockPos pos, BlockState state, Entity entity);
    }

    @FunctionalInterface
    public interface EntityInside {
        void inside(BlockState state, Level level, BlockPos pos, Entity entity);
    }

    @FunctionalInterface
    public interface FallOn {
        boolean fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance);
    }

    @FunctionalInterface
    public interface NeighborChanged {
        void changed(BlockState state, Level level, BlockPos pos);
    }

    @FunctionalInterface
    public interface Tick {
        void tick(BlockState state, Level level, BlockPos pos, RandomSource random);
    }

    @FunctionalInterface
    public interface Signal {
        int signal(BlockState state, BlockGetter level, BlockPos pos, Direction direction);
    }

    @FunctionalInterface
    public interface Comparator {
        int output(BlockState state, Level level, BlockPos pos);
    }

    @FunctionalInterface
    public interface ProjectileHit {
        void hit(Level level, BlockState state, BlockHitResult hit, Projectile projectile);
    }

    @FunctionalInterface
    public interface MachineTick {
        void tick(ServerLevel level, BlockPos pos, BlockState state, MachineData data);
    }
}
