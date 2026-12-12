package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.StopAttackingIfTargetInvalid;
import net.minecraft.world.entity.ai.memory.MemoryMap;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class LegacyBrainHooks {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Afterburner/Legacy");

    private static final Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private LegacyBrainHooks() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Brain.Provider provider(final Collection memories, final Collection sensors) {
        return Brain.provider(memories, sensors, (Brain.ActivitySupplier) entity -> List.of());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Brain makeBrain(final Brain.Provider provider, final Dynamic<?> dynamic) {
        final Brain.Packed packed = unpack(dynamic);
        try {
            final Collection memories = (Collection) Parts.MEMORY_TYPES.invoke(provider);
            final Collection sensors = (Collection) Parts.SENSOR_TYPES.invoke(provider);
            final Brain.ActivitySupplier supplier = (Brain.ActivitySupplier) Parts.ACTIVITIES.invoke(provider);
            List activities;
            try {
                activities = supplier.createActivities(null);
            } catch (final RuntimeException e) {
                activities = List.of();
            }
            return (Brain) Parts.BRAIN.invoke(memories, sensors, activities, packed.memories(), RandomSource.create());
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static <T> DataResult<T> serializeStart(final Brain<?> brain, final DynamicOps<T> ops) {
        return Brain.Packed.CODEC.encodeStart(ops, brain.pack());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addActivityWithConditions(final Brain brain, final Activity activity, final ImmutableList behaviors,
            final Set conditions) {
        brain.addActivity(activity, behaviors, conditions, Set.of());
    }

    public static Brain<?> livingMakeBrain(final LivingEntity self, final Brain.Packed packed, final MethodHandle old) {
        final Tag tag = Brain.Packed.CODEC.encodeStart(NbtOps.INSTANCE, packed).result().orElseGet(CompoundTag::new);
        try {
            return (Brain<?>) old.invoke(self, new Dynamic<>(NbtOps.INSTANCE, tag));
        } catch (final LinkageError e) {
            if (FAILED.add(self.getClass())) {
                LOGGER.warn("1.21 entity {} can't build its brain on 26.3 and gets an empty one: {}", self.getClass().getName(),
                        e.toString());
            }
            return new Brain<LivingEntity>();
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static Brain.Packed unpack(final Dynamic<?> dynamic) {
        return Brain.Packed.CODEC.parse(dynamic).resultOrPartial(error -> LOGGER.debug("1.21 brain memories: {}", error))
                .orElse(Brain.Packed.EMPTY);
    }

    private static final class Parts {
        static final MethodHandle MEMORY_TYPES = getter("memoryTypes", Collection.class);
        static final MethodHandle SENSOR_TYPES = getter("sensorTypes", Collection.class);
        static final MethodHandle ACTIVITIES = getter("activities", Brain.ActivitySupplier.class);
        static final MethodHandle BRAIN = constructor();

        private static MethodHandle getter(final String name, final Class<?> type) {
            try {
                return MethodHandles.privateLookupIn(Brain.Provider.class, MethodHandles.lookup()).findGetter(Brain.Provider.class, name, type);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException("Can't reach Brain.Provider." + name, e);
            }
        }

        private static MethodHandle constructor() {
            try {
                return MethodHandles.privateLookupIn(Brain.class, MethodHandles.lookup()).findConstructor(Brain.class,
                        MethodType.methodType(void.class, Collection.class, Collection.class, List.class, MemoryMap.class,
                                RandomSource.class));
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException("Can't reach Brain's constructor", e);
            }
        }
    }

    public static BehaviorControl<?> stopAttackingIf(final Predicate<LivingEntity> stop) {
        return StopAttackingIfTargetInvalid.<Mob>create((level, target) -> stop.test(target));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static BehaviorControl<?> stopAttackingThen(final BiConsumer erased) {
        final StopAttackingIfTargetInvalid.TargetErasedCallback<Mob> callback = (level, mob, target) -> erased.accept(mob, target);
        return StopAttackingIfTargetInvalid.create(callback);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static BehaviorControl<?> stopAttacking(final Predicate<LivingEntity> stop, final BiConsumer erased,
            final boolean canGrowTiredOfTryingToReachTarget) {
        final StopAttackingIfTargetInvalid.TargetErasedCallback<Mob> callback = (level, mob, target) -> erased.accept(mob, target);
        return StopAttackingIfTargetInvalid.create((level, target) -> stop.test(target), callback, canGrowTiredOfTryingToReachTarget);
    }

    private static final class Lectern {
        static final VoxelShape BASE = Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);
        static final VoxelShape POST = Block.box(4.0, 2.0, 4.0, 12.0, 14.0, 12.0);
        static final VoxelShape COMMON = Shapes.or(BASE, POST);
        static final VoxelShape TOP_PLATE = Block.box(0.0, 15.0, 0.0, 16.0, 15.0, 16.0);
        static final VoxelShape COLLISION = Shapes.or(COMMON, TOP_PLATE);

        static VoxelShape facing(final Direction direction) {
            return Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, direction)
                    .getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        }
    }

    public static VoxelShape lecternBase() {
        return Lectern.BASE;
    }

    public static VoxelShape lecternPost() {
        return Lectern.POST;
    }

    public static VoxelShape lecternCommon() {
        return Lectern.COMMON;
    }

    public static VoxelShape lecternTopPlate() {
        return Lectern.TOP_PLATE;
    }

    public static VoxelShape lecternCollision() {
        return Lectern.COLLISION;
    }

    public static VoxelShape lecternWest() {
        return Lectern.facing(Direction.WEST);
    }

    public static VoxelShape lecternNorth() {
        return Lectern.facing(Direction.NORTH);
    }

    public static VoxelShape lecternEast() {
        return Lectern.facing(Direction.EAST);
    }

    public static VoxelShape lecternSouth() {
        return Lectern.facing(Direction.SOUTH);
    }
}
