package com.afterburner.loader.content.block;

import com.afterburner.loader.api.content.BlockBehaviors;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.content.BlockSlot;
import com.afterburner.loader.content.HotCalls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

public final class BlockLogic {
    private BlockLogic() {}

    public static MutableComponent name(final BlockSlot slot) {
        final Identifier hot = slot.hotId();
        if (hot == null) {
            return Component.translatableWithFallback("block.afterburner_loader.unused", "Unused Afterburner Slot");
        }
        final String fallback = slot.spec().name != null ? slot.spec().name : titleCase(hot.getPath());
        return Component.translatableWithFallback("block." + hot.getNamespace() + "." + hot.getPath().replace('/', '.'),
                fallback);
    }

    public static String titleCase(final String path) {
        final String base = path.substring(path.lastIndexOf('/') + 1);
        final StringBuilder out = new StringBuilder();
        for (final String word : base.split("[_\\-]")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return out.toString();
    }

    public static @Nullable InteractionResult useWithoutItem(final BlockSlot slot, final BlockState state, final Level level,
                                                             final BlockPos pos, final Player player, final BlockHitResult hit) {
        final BlockBehaviors.UseWithoutItem callback = slot.behaviors().onUse;
        if (callback == null) {
            return null;
        }
        try {
            return callback.use(state, level, pos, player, hit);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onUse", t);
            return InteractionResult.PASS;
        }
    }

    public static @Nullable InteractionResult useItemOn(final BlockSlot slot, final ItemStack stack, final BlockState state,
                                                        final Level level, final BlockPos pos, final Player player,
                                                        final InteractionHand hand, final BlockHitResult hit) {
        final BlockBehaviors.UseWithItem callback = slot.behaviors().onUseWithItem;
        if (callback == null) {
            return null;
        }
        try {
            return callback.use(stack, state, level, pos, player, hand, hit);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onUseWithItem", t);
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
    }

    public static void attack(final BlockSlot slot, final BlockState state, final Level level, final BlockPos pos,
                              final Player player) {
        final BlockBehaviors.Attack callback = slot.behaviors().onAttack;
        if (callback != null) {
            try {
                callback.attack(state, level, pos, player);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onAttack", t);
            }
        }
    }

    public static void placed(final BlockSlot slot, final Level level, final BlockPos pos, final BlockState state,
                              final @Nullable LivingEntity placer, final ItemStack stack) {
        final BlockBehaviors.Placed callback = slot.behaviors().onPlaced;
        if (callback != null) {
            try {
                callback.placed(level, pos, state, placer, stack);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onPlaced", t);
            }
        }
    }

    public static void broken(final BlockSlot slot, final ServerLevel level, final BlockPos pos, final BlockState state,
                              final ServerPlayer player, final ItemStack tool) {
        final BlockBehaviors.Broken callback = slot.behaviors().onBroken;
        if (callback != null) {
            try {
                callback.broken(level, pos, state, player, tool);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onBroken", t);
            }
        }
    }

    public static void stepOn(final BlockSlot slot, final Level level, final BlockPos pos, final BlockState state,
                              final Entity entity) {
        final BlockBehaviors.StepOn callback = slot.behaviors().onStepOn;
        if (callback != null) {
            try {
                callback.stepOn(level, pos, state, entity);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onStepOn", t);
            }
        }
    }

    public static void entityInside(final BlockSlot slot, final BlockState state, final Level level, final BlockPos pos,
                                    final Entity entity) {
        final BlockBehaviors.EntityInside callback = slot.behaviors().onEntityInside;
        if (callback != null) {
            try {
                callback.inside(state, level, pos, entity);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onEntityInside", t);
            }
        }
    }

    public static boolean fallOn(final BlockSlot slot, final Level level, final BlockState state, final BlockPos pos,
                                 final Entity entity, final double fallDistance) {
        final BlockBehaviors.FallOn callback = slot.behaviors().onFallOn;
        if (callback == null) {
            return false;
        }
        try {
            return callback.fallOn(level, state, pos, entity, fallDistance);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onFallOn", t);
            return false;
        }
    }

    public static void neighborChanged(final BlockSlot slot, final BlockState state, final Level level, final BlockPos pos) {
        final BlockBehaviors.NeighborChanged callback = slot.behaviors().onNeighborChanged;
        if (callback != null) {
            try {
                callback.changed(state, level, pos);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onNeighborChanged", t);
            }
        }
    }

    public static void tick(final BlockSlot slot, final BlockBehaviors.Tick callback, final String hook,
                            final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (callback != null) {
            try {
                callback.tick(state, level, pos, random);
            } catch (final Throwable t) {
                HotCalls.report(slot, hook, t);
            }
        }
    }

    public static boolean isSignalSource(final BlockSlot slot) {
        return slot.spec().redstonePower >= 0 || slot.behaviors().signal != null;
    }

    public static int signal(final BlockSlot slot, final BlockState state, final BlockGetter level, final BlockPos pos,
                             final Direction direction) {
        final BlockBehaviors.Signal callback = slot.behaviors().signal;
        if (callback != null) {
            try {
                return clampSignal(callback.signal(state, level, pos, direction));
            } catch (final Throwable t) {
                HotCalls.report(slot, "signal", t);
                return 0;
            }
        }
        return Math.max(0, Math.min(15, slot.spec().redstonePower));
    }

    public static boolean hasComparator(final BlockSlot slot) {
        return slot.behaviors().comparator != null;
    }

    public static int comparator(final BlockSlot slot, final BlockState state, final Level level, final BlockPos pos) {
        final BlockBehaviors.Comparator callback = slot.behaviors().comparator;
        if (callback == null) {
            return 0;
        }
        try {
            return clampSignal(callback.output(state, level, pos));
        } catch (final Throwable t) {
            HotCalls.report(slot, "comparatorOutput", t);
            return 0;
        }
    }

    public static void projectileHit(final BlockSlot slot, final Level level, final BlockState state, final BlockHitResult hit,
                                     final Projectile projectile) {
        final BlockBehaviors.ProjectileHit callback = slot.behaviors().onProjectileHit;
        if (callback != null) {
            try {
                callback.hit(level, state, hit, projectile);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onProjectileHit", t);
            }
        }
    }

    public static int experience(final BlockSlot slot, final RandomSource random, final int silkTouchLevel) {
        final BlockSpec spec = slot.spec();
        if (spec.xpMax <= 0 || (silkTouchLevel > 0 && "item".equals(spec.drops))) {
            return 0;
        }
        return spec.xpMin + (spec.xpMax > spec.xpMin ? random.nextInt(spec.xpMax - spec.xpMin + 1) : 0);
    }

    public static boolean canPlantSurvive(final BlockSlot slot, final LevelReader level, final BlockPos pos) {
        if (!slot.isBound() || slot.kind() != BlockKind.PLANT) {
            return true;
        }
        final BlockPos below = pos.below();
        final BlockState ground = level.getBlockState(below);
        if (slot.spec().plantOnAnySurface) {
            return ground.isFaceSturdy(level, below, Direction.UP);
        }
        return ground.is(BlockTags.DIRT) || ground.is(BlockTags.SUPPORTS_VEGETATION) || ground.is(Blocks.FARMLAND);
    }

    public static boolean skipRendering(final BlockSlot slot, final BlockState state, final BlockState neighbor) {
        return !slot.spec().occludes && slot.spec().collision && neighbor.is(state.getBlock());
    }

    private static int clampSignal(final int value) {
        return Math.max(0, Math.min(15, value));
    }
}
