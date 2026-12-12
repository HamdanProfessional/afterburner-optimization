package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import com.google.common.collect.ImmutableSet;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class LegacyCallbackHooks {
    private LegacyCallbackHooks() {
    }

    public static ServerLevel serverLevel(final Level level) {
        return (ServerLevel) level;
    }

    public static Level levelOf(final ServerLevel level) {
        return level;
    }

    public static ServerPlayer serverPlayer(final Player player) {
        return (ServerPlayer) player;
    }

    public static Player playerOf(final ServerPlayer player) {
        return player;
    }

    public static Entity entityOf(final Player player) {
        return player;
    }

    public static Player playerOf(final Entity entity) {
        return (Player) entity;
    }

    public static double toDouble(final float value) {
        return value;
    }

    public static float toFloat(final double value) {
        return (float) value;
    }

    @SuppressWarnings("unchecked")
    public static Optional<Holder<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>> conditionHolder(
            final List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditions) {
        if (conditions.isEmpty()) {
            return Optional.empty();
        }
        final HolderSet<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> set = HolderSet.direct(
                conditions.stream().map(Holder::direct).toList());
        return Optional.of(Holder.direct(
                net.minecraft.world.level.storage.loot.predicates.AllOfCondition.allOf(set)));
    }

    public static List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditions(
            final Optional<Holder<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>> condition) {
        return condition.map(holder -> List.of(holder.value())).orElse(List.of());
    }

    public static Object call(final LegacyCallback callback) {
        try {
            return callback.call();
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public interface LegacyCallback {
        Object call() throws Throwable;
    }

    private static Class<?> translatedCaller(final Class<?> self) {
        Class<?> current = self;
        while (current.getSuperclass() != null && !isGameClass(current.getSuperclass())) {
            current = current.getSuperclass();
        }
        return current;
    }

    private static boolean isGameClass(final Class<?> type) {
        final String name = type.getName();
        return name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.") || name.startsWith("com.mojang.");
    }

    private static boolean declares(final Class<?> owner, final String name, final MethodType type) {
        try {
            owner.getDeclaredMethod(name, type.parameterArray());
            return true;
        } catch (final NoSuchMethodException e) {
            return false;
        }
    }

    static MethodHandle base(final Class<?> self, final String name, final MethodType type) {
        final Class<?> caller;
        try {
            caller = translatedCaller(self);
        } catch (final IllegalStateException e) {
            return null;
        }
        Class<?> owner = caller.getSuperclass();
        while (owner != null && !declares(owner, name, type)) {
            owner = owner.getSuperclass();
        }
        if (owner == null) {
            return null;
        }
        try {
            return MethodHandles.privateLookupIn(caller, MethodHandles.lookup()).findSpecial(owner, name, type, caller);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    private static MethodHandle virtual(final Class<?> owner, final String name, final MethodType type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, name, type);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    public static BlockState updateShape(final BlockBehaviour self, final BlockState state, final LevelReader level,
            final ScheduledTickAccess ticks, final BlockPos pos, final Direction direction, final BlockPos neighborPos,
            final BlockState neighborState, final RandomSource random, final MethodHandle old) {
        if (!(level instanceof final LevelAccessor accessor)) {
            return state;
        }
        return (BlockState) call(() -> old.invoke(self, state, direction, neighborState, accessor, pos, neighborPos));
    }

    public static BlockState superUpdateShape(final BlockBehaviour self, final BlockState state, final Direction direction,
            final BlockState neighborState, final LevelAccessor level, final BlockPos pos, final BlockPos neighborPos) {
        final MethodHandle base = Base.UPDATE_SHAPE.get(self.getClass());
        if (base == null) {
            return state;
        }
        return (BlockState) call(() -> base.invoke(self, state, (LevelReader) level, (ScheduledTickAccess) level, pos, direction,
                neighborPos, neighborState, level.getRandom()));
    }

    public static BlockState stateUpdateShape(final BlockBehaviour.BlockStateBase self, final Direction direction,
            final BlockState neighborState, final LevelAccessor level, final BlockPos pos, final BlockPos neighborPos) {
        return self.updateShape((LevelReader) level, (ScheduledTickAccess) level, pos, direction, neighborPos, neighborState,
                level.getRandom());
    }

    public static void onRemove(final BlockBehaviour self, final BlockState state, final ServerLevel level, final BlockPos pos,
            final boolean movedByPiston, final MethodHandle old) {
        final BlockState newState = level.getBlockState(pos);
        call(() -> {
            old.invoke(self, state, level, pos, newState, movedByPiston);
            return null;
        });
    }

    public static void superOnRemove(final BlockBehaviour self, final BlockState state, final Level level, final BlockPos pos,
            final BlockState newState, final boolean movedByPiston) {
        if (level instanceof ServerLevel server) {
            final MethodHandle base = Base.AFFECT_NEIGHBORS.get(self.getClass());
            if (base != null) {
                call(() -> {
                    base.invoke(self, state, server, pos, movedByPiston);
                    return null;
                });
            }
        }
    }

    public static ResourceKey<?> lootTable(final BlockBehaviour self) {
        return self.getLootTable().orElse(null);
    }

    public static ItemStack cloneItemStackBridge(final BlockBehaviour self, final LevelReader level, final BlockPos pos,
            final BlockState state, final boolean includeData, final MethodHandle old) {
        return (ItemStack) call(() -> old.invoke(self, level, pos, state));
    }

    public static ItemStack cloneItemStack(final BlockBehaviour self, final LevelReader level, final BlockPos pos,
            final BlockState state) {
        if (Base.CLONE == null) {
            return self instanceof Block block ? new ItemStack(block) : ItemStack.EMPTY;
        }
        return (ItemStack) call(() -> Base.CLONE.invoke(self, level, pos, state, false));
    }

    public static ItemStack superCloneItemStack(final BlockBehaviour self, final LevelReader level, final BlockPos pos,
            final BlockState state) {
        final MethodHandle base = Base.CLONE_SPECIAL.get(self.getClass());
        if (base == null) {
            return self instanceof Block block ? new ItemStack(block) : ItemStack.EMPTY;
        }
        return (ItemStack) call(() -> base.invoke(self, level, pos, state, false));
    }

    public static void entityInsideBridge(final Block self, final BlockState state, final Level level, final BlockPos pos,
            final Entity entity, final InsideBlockEffectApplier effects, final boolean edge, final MethodHandle old) {
        call(() -> {
            old.invoke(self, state, level, pos, entity);
            return null;
        });
    }

    public static void superEntityInside(final Block self, final BlockState state, final Level level, final BlockPos pos,
            final Entity entity) {
        final MethodHandle base = Base.ENTITY_INSIDE.get(self.getClass());
        if (base != null) {
            call(() -> {
                base.invoke(self, state, level, pos, entity, InsideBlockEffectApplier.NOOP, false);
                return null;
            });
        }
    }

    public static void entityInside(final Block self, final BlockState state, final Level level, final BlockPos pos,
            final Entity entity) {
        if (Base.ENTITY_INSIDE_VIRTUAL == null) {
            return;
        }
        call(() -> {
            Base.ENTITY_INSIDE_VIRTUAL.invoke(self, state, level, pos, entity, InsideBlockEffectApplier.NOOP, false);
            return null;
        });
    }

    public static void bounceBridge(final Block self, final Level level, final BlockState state, final BlockPos pos,
            final Entity entity, final double fallDistance, final MethodHandle old) {
        call(() -> {
            old.invoke(self, level, entity);
            return null;
        });
    }

    public static void updateEntityAfterFallOn(final BlockBehaviour self, final BlockGetter level, final Entity entity) {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));
    }

    public static void superUpdateEntityAfterFallOn(final Block self, final BlockGetter level, final Entity entity) {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));
    }

    public static void handleNeighborChanged(final BlockBehaviour.BlockStateBase self, final Level level,
            final BlockPos pos, final Block block, final BlockPos fromPos, final boolean movedByPiston) {
        self.handleNeighborChanged(level, pos, block, orientation(pos, fromPos), movedByPiston);
    }

    public static Vec3 getOffset(final BlockBehaviour.BlockStateBase self, final BlockGetter level, final BlockPos pos) {
        return self.getOffset(pos);
    }

    public static boolean emissiveRendering(final BlockBehaviour.BlockStateBase self, final BlockGetter level,
            final BlockPos pos) {
        return self.emissiveRendering();
    }

    public static net.minecraft.world.phys.shapes.VoxelShape getOcclusionShape(
            final BlockBehaviour.BlockStateBase self, final BlockGetter level, final BlockPos pos) {
        return self.getOcclusionShape();
    }

    public static net.minecraft.world.phys.shapes.VoxelShape getFaceOcclusionShape(
            final BlockBehaviour.BlockStateBase self, final BlockGetter level, final BlockPos pos, final Direction direction) {
        return self.getFaceOcclusionShape(direction);
    }

    public static Holder<Block> getBlockHolder(final BlockBehaviour.BlockStateBase self) {
        return self.getBlock().builtInRegistryHolder();
    }

    public static LegacyItemInteractionResult useItemOn(final BlockBehaviour.BlockStateBase self, final ItemStack stack,
            final Level level, final Player player, final InteractionHand hand, final net.minecraft.world.phys.BlockHitResult hit) {
        return LegacyItemInteractionResult.of(self.useItemOn(stack, level, player, hand, hit));
    }

    public static boolean shouldRenderFace(final BlockState state, final BlockGetter level, final BlockPos pos,
            final Direction direction, final BlockPos neighborPos) {
        return Block.shouldRenderFace(level, pos, state, level.getBlockState(neighborPos), direction);
    }

    public static void neighborChangedBridge(final BlockBehaviour self, final BlockState state, final Level level,
            final BlockPos pos, final Block block, final Orientation orientation, final boolean movedByPiston,
            final MethodHandle old) {
        final BlockPos fromPos = pos.relative(orientation.getFront());
        call(() -> {
            old.invoke(self, state, level, pos, block, fromPos, movedByPiston);
            return null;
        });
    }

    public static void superNeighborChanged(final BlockBehaviour self, final BlockState state, final Level level,
            final BlockPos pos, final Block block, final BlockPos fromPos, final boolean movedByPiston) {
        final MethodHandle base = Base.NEIGHBOR_CHANGED.get(self.getClass());
        if (base != null) {
            call(() -> {
                base.invoke(self, state, level, pos, block, orientation(pos, fromPos), movedByPiston);
                return null;
            });
        }
    }

    private static Direction directionFromDelta(final int x, final int y, final int z) {
        if (x == 0) {
            if (y == 0) {
                if (z > 0) {
                    return Direction.SOUTH;
                }
                return z < 0 ? Direction.NORTH : null;
            }
            if (z == 0) {
                return y > 0 ? Direction.UP : Direction.DOWN;
            }
            return null;
        }
        if (y == 0 && z == 0) {
            return x > 0 ? Direction.EAST : Direction.WEST;
        }
        return null;
    }

    public static Orientation orientation(final BlockPos pos, final BlockPos fromPos) {
        Direction front = directionFromDelta(fromPos.getX() - pos.getX(), fromPos.getY() - pos.getY(),
                fromPos.getZ() - pos.getZ());
        if (front == null) {
            front = Direction.NORTH;
        }
        final Direction up = front.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
        return Orientation.of(up, front, null);
    }

    public static Predicate<BlockState> statePredicate(final BlockBehaviour.StatePredicate predicate) {
        return state -> predicate.test(state, net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static BlockBehaviour.StatePredicate statePredicateBack(final Predicate<BlockState> predicate) {
        return (state, level, pos) -> predicate.test(state);
    }

    public static BlockBehaviour.PostProcess postProcess(final BlockBehaviour.StatePredicate predicate) {
        return (state, level, pos) -> predicate.test(state, level, pos) ? pos : null;
    }

    public static BlockBehaviour.StatePredicate postProcessBack(final BlockBehaviour.PostProcess postProcess) {
        return (state, level, pos) -> postProcess.getPostProcessPos(state, level, pos) != null;
    }

    public interface OffsetFunction extends BlockBehaviour.OffsetFunction {
        Vec3 evaluate(BlockState state, BlockGetter level, BlockPos pos);

        @Override
        default Vec3 evaluate(final BlockState state, final BlockPos pos) {
            return evaluate(state, null, pos);
        }
    }

    public static boolean isValidBonemealTarget(final BonemealableBlock self, final LevelReader level, final BlockPos pos,
            final BlockState state) {
        return self.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION);
    }

    public static boolean isBonemealSuccess(final BonemealableBlock self, final Level level, final RandomSource random,
            final BlockPos pos, final BlockState state) {
        return self.isBonemealSuccess(level, random, pos, state, BonemealSource.INTERACTION);
    }

    public static void performBonemeal(final BonemealableBlock self, final ServerLevel level, final RandomSource random,
            final BlockPos pos, final BlockState state) {
        self.performBonemeal(level, random, pos, state, BonemealSource.INTERACTION);
    }

    public static void superPerformBonemeal(final BonemealableBlock self, final ServerLevel level, final RandomSource random,
            final BlockPos pos, final BlockState state) {
        final MethodHandle base = Base.PERFORM_BONEMEAL.get(self.getClass());
        if (base != null) {
            call(() -> {
                base.invoke(self, level, random, pos, state, BonemealSource.INTERACTION);
                return null;
            });
        }
    }

    public static void inventoryTick(final Item self, final ItemStack stack, final ServerLevel level, final Entity entity,
            final EquipmentSlot equipmentSlot, final MethodHandle old) {
        int slot = -1;
        boolean selected = equipmentSlot == EquipmentSlot.MAINHAND;
        if (entity instanceof Player player) {
            final Inventory inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (inventory.getItem(i) == stack) {
                    slot = i;
                    selected = i == inventory.getSelectedSlot();
                    break;
                }
            }
        } else if (equipmentSlot != null) {
            slot = equipmentSlot.getIndex();
        }
        final int itemSlot = slot;
        final boolean isSelected = selected;
        call(() -> {
            old.invoke(self, stack, level, entity, itemSlot, isSelected);
            return null;
        });
    }

    public static DyeItem byColor(final DyeColor color) {
        return (DyeItem) Items.DYE.pick(color);
    }

    public static void inventoryTick(final Item self, final ItemStack stack, final Level level, final Entity entity,
            final int slot, final boolean selected) {
        if (level instanceof ServerLevel server) {
            self.inventoryTick(stack, server, entity, equipmentSlot(slot, selected));
        }
    }

    public static void superInventoryTick(final Item self, final ItemStack stack, final Level level, final Entity entity,
            final int slot, final boolean selected) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        final MethodHandle base = Base.INVENTORY_TICK.get(self.getClass());
        if (base != null) {
            final EquipmentSlot equipment = equipmentSlot(slot, selected);
            call(() -> {
                base.invoke(self, stack, server, entity, equipment);
                return null;
            });
        }
    }

    private static EquipmentSlot equipmentSlot(final int slot, final boolean selected) {
        if (slot >= 36 && slot <= 39) {
            return switch (slot) {
                case 36 -> EquipmentSlot.FEET;
                case 37 -> EquipmentSlot.LEGS;
                case 38 -> EquipmentSlot.CHEST;
                default -> EquipmentSlot.HEAD;
            };
        }
        if (slot == 40) {
            return EquipmentSlot.OFFHAND;
        }
        return selected && slot >= 0 && slot <= 8 ? EquipmentSlot.MAINHAND : null;
    }

    public static FoodProperties foodProperties(final ItemStack stack, final LivingEntity entity) {
        return stack.get(DataComponents.FOOD);
    }

    public static FoodProperties itemFoodProperties(final Item self, final ItemStack stack, final LivingEntity entity) {
        return stack.get(DataComponents.FOOD);
    }

    public static boolean isOnCooldown(final ItemCooldowns self, final Item item) {
        return self.isOnCooldown(new ItemStack(item));
    }

    public static void onCraftedBy(final ItemStack self, final Level level, final Player player, final int amount) {
        self.onCraftedBy(player, amount);
    }

    public static void itemOnCraftedByBridge(final Item self, final ItemStack stack, final Player player,
            final MethodHandle old) {
        call(() -> {
            old.invoke(self, stack, player.level(), player);
            return null;
        });
    }

    public static void itemOnCraftedBy(final Item self, final ItemStack stack, final Level level, final Player player) {
        self.onCraftedBy(stack, player);
    }

    public static void superItemOnCraftedBy(final Item self, final ItemStack stack, final Level level, final Player player) {
        final MethodHandle base = Base.ITEM_ON_CRAFTED.get(self.getClass());
        if (base != null) {
            call(() -> {
                base.invoke(self, stack, player);
                return null;
            });
        }
    }

    public static String itemDescriptionId(final Item self, final ItemStack stack) {
        return self.getDescriptionId();
    }

    public static boolean releaseUsingBridge(final Item self, final ItemStack stack, final Level level,
            final LivingEntity entity, final int remaining, final MethodHandle old) {
        call(() -> {
            old.invoke(self, stack, level, entity, remaining);
            return null;
        });
        return false;
    }

    public static void releaseUsing(final Item self, final ItemStack stack, final Level level, final LivingEntity entity,
            final int remaining) {
        self.releaseUsing(stack, level, entity, remaining);
    }

    public static void superReleaseUsing(final Item self, final ItemStack stack, final Level level, final LivingEntity entity,
            final int remaining) {
        final MethodHandle base = Base.RELEASE_USING.get(self.getClass());
        if (base != null) {
            call(() -> base.invoke(self, stack, level, entity, remaining));
        }
    }

    public static boolean isRepairable(final ItemStack self) {
        return self.isDamageableItem();
    }

    public static boolean isValidRepairItem(final Item self, final ItemStack stack, final ItemStack repair) {
        return stack.isValidRepairItem(repair);
    }

    public static LegacyInteractionResultHolder<?> startUsingInstantly(final Level level, final Player player,
            final InteractionHand hand) {
        return LegacyInteractionResultHolder.of(ItemUtils.startUsingInstantly(level, player, hand));
    }

    public static String creatorModId(final Item self, final ItemStack stack) {
        final Identifier id = BuiltInRegistries.ITEM.getKey(self);
        return id == null || "minecraft".equals(id.getNamespace()) ? null : id.getNamespace();
    }

    public static boolean blockItemUpdateTag(final BlockItem self, final BlockPos pos, final Level level, final Player player,
            final ItemStack stack, final BlockState state) {
        return BlockItem.updateCustomBlockEntityTag(level, player, pos, stack);
    }

    public static boolean superBlockItemUpdateTag(final BlockItem self, final BlockPos pos, final Level level,
            final Player player, final ItemStack stack, final BlockState state) {
        return BlockItem.updateCustomBlockEntityTag(level, player, pos, stack);
    }

    public static void setBlockEntityData(final ItemStack stack,
            final net.minecraft.world.level.block.entity.BlockEntityType<?> type, final CompoundTag tag) {
        final CompoundTag copy = tag.copy();
        copy.remove("id");
        if (copy.isEmpty()) {
            stack.remove(DataComponents.BLOCK_ENTITY_DATA);
        } else {
            stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(type, copy));
        }
    }

    public static void knockback(final LivingEntity self, final double powerX, final double powerY, final double powerZ) {
        self.knockback(powerX, powerY, powerZ, (DamageSource) null, 0.0F);
    }

    public static Iterable<ItemStack> armorSlots(final LivingEntity self) {
        return List.of(self.getItemBySlot(EquipmentSlot.FEET), self.getItemBySlot(EquipmentSlot.LEGS),
                self.getItemBySlot(EquipmentSlot.CHEST), self.getItemBySlot(EquipmentSlot.HEAD));
    }

    public static Optional<Entity> entityTypeCreate(final CompoundTag tag, final Level level) {
        return EntityType.create(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), tag), level,
                new EntitySpawnRequest(EntitySpawnReason.LOAD, false));
    }

    public static Optional<EntityType<?>> entityTypeByString(final String name) {
        final Identifier id = Identifier.tryParse(name);
        return id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
    }

    public static void incrementOpeners(final net.minecraft.world.level.block.entity.ContainerOpenersCounter self,
            final Player player, final Level level, final BlockPos pos, final BlockState state) {
        self.incrementOpeners(player, level, pos, state, 0.0);
    }

    public static Identifier blockEntityTypeKey(
            final net.minecraft.world.level.block.entity.BlockEntityType<?> type) {
        return BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
    }

    public static void saveToItem(final net.minecraft.world.level.block.entity.BlockEntity self, final ItemStack stack,
            final net.minecraft.core.HolderLookup.Provider registries) {
        final CompoundTag tag = self.saveCustomOnly(registries);
        if (tag.isEmpty()) {
            stack.remove(DataComponents.BLOCK_ENTITY_DATA);
        } else {
            stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(self.getType(), tag));
        }
        stack.applyComponents(self.collectComponents());
    }

    public static void addPlant(final net.minecraft.world.level.block.FlowerPotBlock self, final Identifier id,
            final java.util.function.Supplier<? extends Block> fullPot) {
        self.addPlant(id, fullPot);
    }

    public static Entity loadEntityRecursive(final CompoundTag tag, final Level level,
            final Function<Entity, Entity> processor) {
        return EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false),
                processor::apply);
    }

    public static void angerNearbyPiglins(final Player player, final boolean angerOnlyIfCanSee) {
        if (player.level() instanceof ServerLevel server) {
            net.minecraft.world.entity.monster.piglin.PiglinAi.angerNearbyPiglins(server, player, angerOnlyIfCanSee);
        }
    }

    public static boolean teleportToBridge(final Entity self, final ServerLevel level, final double x, final double y,
            final double z, final Set<Relative> relative, final float yRot, final float xRot, final boolean resetCamera,
            final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, level, x, y, z, relative, yRot, xRot));
    }

    public static boolean teleportTo(final Entity self, final ServerLevel level, final double x, final double y,
            final double z, final Set<Relative> relative, final float yRot, final float xRot) {
        return self.teleportTo(level, x, y, z, relative, yRot, xRot, false);
    }

    public static boolean superTeleportTo(final Entity self, final ServerLevel level, final double x, final double y,
            final double z, final Set<Relative> relative, final float yRot, final float xRot) {
        final MethodHandle base = Base.TELEPORT_TO.get(self.getClass());
        if (base == null) {
            return false;
        }
        return (Boolean) call(() -> base.invoke(self, level, x, y, z, relative, yRot, xRot, false));
    }

    public static void serverPlayerTeleportTo(final ServerPlayer self, final ServerLevel level, final double x,
            final double y, final double z, final float yRot, final float xRot) {
        self.teleportTo(level, x, y, z, Set.of(), yRot, xRot, false);
    }

    public static void playNotifySound(final Player self, final SoundEvent sound, final SoundSource source,
            final float volume, final float pitch) {
        if (self instanceof final ServerPlayer server) {
            server.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source, self.getX(), self.getY(), self.getZ(),
                    volume, pitch, self.getRandom().nextLong()));
        } else if (self.level().isClientSide()) {
            self.level().playLocalSound(self.getX(), self.getY(), self.getZ(), sound, source, volume, pitch, false);
        }
    }

    public static void sendSystemMessage(final Entity self, final Component message) {
        if (self instanceof net.minecraft.commands.CommandSource source) {
            source.sendSystemMessage(message);
        }
    }

    public static Level getCommandSenderWorld(final Entity self) {
        return self.level();
    }

    public static boolean isInWaterRainOrBubble(final Entity self) {
        return self.isInWaterOrRain();
    }

    public static void lerpTo(final Entity self, final double x, final double y, final double z, final float yRot,
            final float xRot, final int steps) {
        self.moveOrInterpolateTo(new Vec3(x, y, z), yRot, xRot);
    }

    public static BlockPos getRespawnPosition(final ServerPlayer self) {
        final ServerPlayer.RespawnConfig config = self.getRespawnConfig();
        return config == null ? null : config.respawnData().pos();
    }

    public static net.minecraft.commands.CommandSourceStack createCommandSourceStack(final Player self) {
        return self instanceof ServerPlayer server ? server.createCommandSourceStack() : null;
    }

    public static java.util.UUID getOwnerUUID(final OwnableEntity self) {
        final EntityReference<LivingEntity> reference = self.getOwnerReference();
        return reference == null ? null : reference.getUUID();
    }

    public static EntityReference<LivingEntity> ownerReferenceBridge(final OwnableEntity self, final MethodHandle old) {
        final java.util.UUID id = (java.util.UUID) call(() -> old.invoke(self));
        return id == null ? null : EntityReference.of(id);
    }

    @SuppressWarnings("unchecked")
    public static void accountSimpleStack(final StackedContents<?> self, final ItemStack stack) {
        ((StackedContents<ItemStack>) self).account(stack, 1);
    }

    public static net.minecraft.world.phys.EntityHitResult getEntityHitResult(final Level level, final Entity entity,
            final Vec3 start, final Vec3 end, final AABB box, final Predicate<Entity> predicate) {
        return net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level, entity, start, end, box,
                predicate, 0.3F);
    }

    public static TargetingConditions selector(final TargetingConditions self, final Predicate<LivingEntity> predicate) {
        return self.selector(selectorOf(predicate));
    }

    public static TargetingConditions.Selector selectorOf(final Predicate<LivingEntity> predicate) {
        return (entity, level) -> predicate.test(entity);
    }

    public static Predicate<LivingEntity> selectorBack(final TargetingConditions.Selector selector) {
        return entity -> entity.level() instanceof ServerLevel server && selector.test(entity, server);
    }

    public static void walkUpdate(final net.minecraft.world.entity.WalkAnimationState self, final float speed,
            final float positionScale) {
        self.update(speed, positionScale, 1.0F);
    }

    public static List<Player> getNearbyPlayers(final net.minecraft.world.level.EntityGetter self,
            final TargetingConditions conditions, final LivingEntity target, final AABB area) {
        final List<Player> out = new ArrayList<>();
        if (!(self instanceof ServerLevel server)) {
            return out;
        }
        for (final Player player : server.players()) {
            if (area.contains(player.getX(), player.getY(), player.getZ()) && conditions.test(server, target, player)) {
                out.add(player);
            }
        }
        return out;
    }

    public static <T extends LivingEntity> List<T> getNearbyEntities(
            final net.minecraft.world.level.EntityGetter self, final Class<T> type, final TargetingConditions conditions,
            final LivingEntity target, final AABB area) {
        if (!(self instanceof ServerLevel server)) {
            return List.of();
        }
        return server.getEntitiesOfClass(type, area, entity -> conditions.test(server, target, entity));
    }

    private static final java.util.Map<Brain<?>, LegacySchedule> SCHEDULES = new java.util.WeakHashMap<>();
    private static final java.util.Map<Brain<?>, Long> LAST_SCHEDULE_UPDATE = new java.util.WeakHashMap<>();

    public static void setSchedule(final Brain<?> self, final LegacySchedule schedule) {
        synchronized (SCHEDULES) {
            SCHEDULES.put(self, schedule);
        }
    }

    public static void updateActivityFromSchedule(final Brain<?> self, final long dayTime, final long gameTime) {
        final LegacySchedule schedule;
        synchronized (SCHEDULES) {
            schedule = SCHEDULES.get(self);
        }
        if (schedule == null) {
            return;
        }
        synchronized (LAST_SCHEDULE_UPDATE) {
            final Long last = LAST_SCHEDULE_UPDATE.get(self);
            if (last != null && gameTime - last <= 20L) {
                return;
            }
            LAST_SCHEDULE_UPDATE.put(self, gameTime);
        }
        final Activity activity = schedule.getActivityAt((int) (dayTime % 24000L));
        if (!self.getActiveActivities().contains(activity)) {
            self.setActiveActivityIfPossible(activity);
        }
    }

    public static void addActivity(final Brain<?> self, final Activity activity,
            final com.google.common.collect.ImmutableList<? extends com.mojang.datafixers.util.Pair<Integer,
                    ? extends net.minecraft.world.entity.ai.behavior.BehaviorControl<?>>> behaviors) {
        @SuppressWarnings("unchecked")
        final com.google.common.collect.ImmutableList<? extends com.mojang.datafixers.util.Pair<Integer,
                ? extends net.minecraft.world.entity.ai.behavior.BehaviorControl<? super LivingEntity>>> cast =
                (com.google.common.collect.ImmutableList<? extends com.mojang.datafixers.util.Pair<Integer,
                        ? extends net.minecraft.world.entity.ai.behavior.BehaviorControl<? super LivingEntity>>>) (Object) behaviors;
        ((Brain<LivingEntity>) self).addActivity(activity, cast, Set.of(), Set.of());
    }

    public static boolean effectTickBridge(final MobEffect self, final ServerLevel level, final LivingEntity entity,
            final int amplifier, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, entity, amplifier));
    }

    public static boolean effectTick(final MobEffect self, final LivingEntity entity, final int amplifier) {
        return entity.level() instanceof ServerLevel server && self.applyEffectTick(server, entity, amplifier);
    }

    public static boolean superEffectTick(final MobEffect self, final LivingEntity entity, final int amplifier) {
        if (!(entity.level() instanceof ServerLevel server)) {
            return false;
        }
        final MethodHandle base = Base.EFFECT_TICK.get(self.getClass());
        if (base == null) {
            return true;
        }
        return (Boolean) call(() -> base.invoke(self, server, entity, amplifier));
    }

    public static void instantaneousEffectBridge(final MobEffect self, final ServerLevel level, final Entity source,
            final Entity indirectSource, final LivingEntity target, final int amplifier, final double scale,
            final MethodHandle old) {
        call(() -> {
            old.invoke(self, source, indirectSource, target, amplifier, scale);
            return null;
        });
    }

    public static void instantaneousEffect(final MobEffect self, final Entity source, final Entity indirectSource,
            final LivingEntity target, final int amplifier, final double scale) {
        if (target.level() instanceof ServerLevel server) {
            self.applyInstantaneousEffect(server, source, indirectSource, target, amplifier, scale);
        }
    }

    public static void superInstantaneousEffect(final MobEffect self, final Entity source, final Entity indirectSource,
            final LivingEntity target, final int amplifier, final double scale) {
        if (!(target.level() instanceof ServerLevel server)) {
            return;
        }
        final MethodHandle base = Base.INSTANTANEOUS.get(self.getClass());
        if (base != null) {
            call(() -> {
                base.invoke(self, server, source, indirectSource, target, amplifier, scale);
                return null;
            });
        }
    }

    public static List<RecipeHolder<?>> getRecipesFor(final RecipeManager self, final RecipeType<?> type,
            final RecipeInput input, final Level level) {
        final List<RecipeHolder<?>> out = new ArrayList<>();
        for (final RecipeHolder<?> holder : self.getRecipes()) {
            final Recipe<?> recipe = holder.value();
            if (recipe.getType() == type && ((Recipe) recipe).matches(input, level)) {
                out.add(holder);
            }
        }
        return out;
    }

    public static Optional<RecipeHolder<?>> getRecipeFor(final RecipeManager self, final RecipeType<?> type,
            final RecipeInput input, final Level level, final Identifier id) {
        return self.byKey(ResourceKey.create(Registries.RECIPE, id))
                .filter(holder -> holder.value().getType() == type && ((Recipe) holder.value()).matches(input, level));
    }

    public static ItemStack assemble(final Recipe<?> self, final RecipeInput input,
            final net.minecraft.core.HolderLookup.Provider registries) {
        return ((Recipe) self).assemble(input);
    }

    public static ItemStack assemble(final Recipe<?> self, final CraftingInput input,
            final net.minecraft.core.HolderLookup.Provider registries) {
        return ((Recipe) self).assemble(input);
    }

    public static ItemStack superAssemble(final Recipe<?> self, final RecipeInput input,
            final net.minecraft.core.HolderLookup.Provider registries) {
        final MethodHandle base = Base.ASSEMBLE.get(self.getClass());
        if (base == null) {
            return ItemStack.EMPTY;
        }
        return (ItemStack) call(() -> base.invoke(self, input));
    }

    public static ItemStack superCraftingAssemble(final CraftingRecipe self, final CraftingInput input,
            final net.minecraft.core.HolderLookup.Provider registries) {
        final MethodHandle base = Base.CRAFTING_ASSEMBLE.get(self.getClass());
        if (base == null) {
            return ItemStack.EMPTY;
        }
        return (ItemStack) call(() -> base.invoke(self, input));
    }

    public static net.minecraft.core.NonNullList<ItemStack> remainingItems(
            final CraftingRecipe self, final RecipeInput input) {
        return self.getRemainingItems((CraftingInput) input);
    }

    public static CraftingInput craftingInput(final RecipeInput input) {
        return (CraftingInput) input;
    }

    public static RecipeInput recipeInput(final CraftingInput input) {
        return input;
    }

    public static java.util.UUID loadUUID(final Tag tag) {
        if (tag.getType() != IntArrayTag.TYPE) {
            throw new IllegalArgumentException("Expected int array for UUID, got " + tag.getType().getName());
        }
        return UUIDUtil.uuidFromIntArray(((IntArrayTag) tag).getAsIntArray());
    }

    public static IntArrayTag createUUID(final java.util.UUID uuid) {
        return new IntArrayTag(UUIDUtil.uuidToIntArray(uuid));
    }

    public static Vec3 getBottomCenter(final BlockPos self) {
        return Vec3.atBottomCenterOf(self);
    }

    public static LegacyLootPoolSingletonContainer.Builder lootTableItem(
            final net.minecraft.world.level.ItemLike item) {
        final net.minecraft.world.level.storage.loot.entries.UniformContainerBase.Builder<?> inner =
                net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(item);
        return new LegacyLootPoolSingletonContainer.Builder() {
            @Override
            public LegacyLootPoolSingletonContainer.Builder when(final net.minecraft.world.level.storage.loot.predicates.LootItemCondition.Builder condition) {
                inner.when(Holder.direct(condition.build()));
                return this;
            }

            @Override
            public LegacyLootPoolSingletonContainer.Builder apply(final net.minecraft.world.level.storage.loot.functions.LootItemFunction.Builder function) {
                inner.apply(Holder.direct(function.build()));
                return this;
            }

            @Override
            public LegacyLootPoolSingletonContainer.Builder setWeight(final int weight) {
                inner.setWeight(weight);
                return this;
            }

            @Override
            public LegacyLootPoolSingletonContainer.Builder setQuality(final int quality) {
                inner.setQuality(quality);
                return this;
            }

            @Override
            public net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer build() {
                return inner.build();
            }
        };
    }

    public static void setUnsaved(final LevelChunk self, final boolean unsaved) {
        if (unsaved) {
            self.markUnsaved();
        }
    }

    public static float getAsFloat(final FloatTag self) {
        return self.floatValue();
    }

    public static short getAsShort(final ShortTag self) {
        return self.shortValue();
    }

    public static void putIntArray(final CompoundTag self, final String key, final List<Integer> values) {
        final int[] array = new int[values.size()];
        for (int i = 0; i < array.length; i++) {
            array[i] = values.get(i);
        }
        self.putIntArray(key, array);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Set<java.util.Map.Entry<DataComponentType<?>, Optional<?>>> entrySet(final DataComponentPatch self) {
        final Set<java.util.Map.Entry<DataComponentType<?>, Optional<?>>> out = new LinkedHashSet<>();
        final DataComponentPatch.SplitResult split = self.split();
        for (final net.minecraft.core.component.TypedDataComponent<?> added : split.added()) {
            out.add(new java.util.AbstractMap.SimpleImmutableEntry<>(added.type(), Optional.of(added.value())));
        }
        for (final DataComponentType<?> removed : split.removed()) {
            out.add(new java.util.AbstractMap.SimpleImmutableEntry<>(removed, Optional.empty()));
        }
        return out;
    }

    public static Optional<?> getComponent(final DataComponentPatch self, final DataComponentType<?> type) {
        final DataComponentPatch.SplitResult split = self.split();
        if (split.added().has(type)) {
            return Optional.ofNullable(split.added().get(type));
        }
        return split.removed().contains(type) ? Optional.empty() : null;
    }

    public static Direction fromDelta(final int x, final int y, final int z) {
        if (x == 0) {
            if (y == 0) {
                if (z > 0) {
                    return Direction.SOUTH;
                }
                return z < 0 ? Direction.NORTH : null;
            }
            if (z == 0) {
                return y > 0 ? Direction.UP : Direction.DOWN;
            }
            return null;
        }
        if (y == 0 && z == 0) {
            return x > 0 ? Direction.EAST : Direction.WEST;
        }
        return null;
    }

    public static net.minecraft.core.HolderOwner<?> holderOwner(final net.minecraft.core.Registry<?> self) {
        return self;
    }

    public static long chunkPosAsLong(final BlockPos pos) {
        return net.minecraft.world.level.ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static TicketType createTicketType(final String name,
            final java.util.Comparator<?> comparator) {
        return new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);
    }

    public static void tryClear(final Object value) {
        if (value instanceof Clearable clearable) {
            clearable.clearContent();
        }
    }

    public static ClientboundMoveVehiclePacket moveVehiclePacket(final Entity entity) {
        return ClientboundMoveVehiclePacket.fromEntity(entity);
    }

    @SuppressWarnings("unchecked")
    public static net.minecraft.core.registries.codec.RegistryFixedCodec<?> fixedCodec(
            final ResourceKey<? extends net.minecraft.core.Registry<?>> key) {
        return (net.minecraft.core.registries.codec.RegistryFixedCodec<?>)
                net.minecraft.core.registries.codec.RegistryFixedCodec.create(
                        (ResourceKey) key);
    }

    @SuppressWarnings("unchecked")
    public static net.minecraft.core.registries.codec.RegistryFileCodec<?> fileCodec(
            final ResourceKey<? extends net.minecraft.core.Registry<?>> key,
            final com.mojang.serialization.Codec<?> codec) {
        return (net.minecraft.core.registries.codec.RegistryFileCodec<?>)
                net.minecraft.core.registries.codec.RegistryFileCodec.create((ResourceKey) key,
                        (com.mojang.serialization.Codec) codec, true);
    }

    public static boolean isSingleplayerOwner(final net.minecraft.server.MinecraftServer self,
            final com.mojang.authlib.GameProfile profile) {
        return self.isSingleplayerOwner(new NameAndId(profile));
    }

    public static ClientboundExplodePacket explodePacket(final double x, final double y, final double z, final float power,
            final List<BlockPos> toBlow, final Vec3 knockback, final net.minecraft.world.level.Explosion.BlockInteraction interaction,
            final ParticleOptions small, final ParticleOptions large, final Holder<SoundEvent> sound) {
        final ParticleOptions particle = large != null ? large : small;
        final WeightedList<ExplosionParticleInfo> blockParticles = small == null ? WeightedList.of()
                : WeightedList.of(new ExplosionParticleInfo(small, 0.5F, 0.5F));
        return new ClientboundExplodePacket(new Vec3(x, y, z), power, toBlow.size(), Optional.ofNullable(knockback),
                particle, sound, blockParticles, true);
    }

    public static boolean ultraWarm(final net.minecraft.world.level.dimension.DimensionType self) {
        final net.minecraft.world.attribute.EnvironmentAttributeMap.Entry<Boolean, ?> entry =
                self.attributes().get(net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES);
        return entry != null && Boolean.TRUE.equals(entry.applyModifier(
                net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES.defaultValue()));
    }

    public static net.minecraft.world.level.biome.Biome.Precipitation getPrecipitationAt(
            final net.minecraft.world.level.biome.Biome self, final BlockPos pos) {
        return self.getPrecipitationAt(pos, pos.getY());
    }

    public static void fillFromWorld(final StructureTemplate self, final Level level, final BlockPos pos,
            final net.minecraft.core.Vec3i size, final boolean keepLiquids, final Block ignoredBlock) {
        self.fillFromWorld(level, pos, size, keepLiquids, List.of(ignoredBlock));
    }

    public static boolean jigsawCanAttach(final StructureTemplate.StructureBlockInfo first,
            final StructureTemplate.StructureBlockInfo second) {
        return JigsawBlock.canAttach(StructureTemplate.JigsawBlockInfo.parse(first),
                StructureTemplate.JigsawBlockInfo.parse(second));
    }

    public static boolean isAscending(final RailShape self) {
        return self == RailShape.ASCENDING_EAST || self == RailShape.ASCENDING_WEST
                || self == RailShape.ASCENDING_NORTH || self == RailShape.ASCENDING_SOUTH;
    }

    public static DyedItemColor dyedItemColor(final int rgb, final boolean showInTooltip) {
        return new DyedItemColor(rgb);
    }

    public static CustomModelData customModelData(final int value) {
        return new CustomModelData(List.of((float) value), List.of(), List.of(), List.of());
    }

    public static String potionName(final Optional<Holder<Potion>> potion, final String prefix) {
        String name = potion.map(holder -> holder.value().name()).filter(value -> value != null).orElse(null);
        if (name == null) {
            name = potion.flatMap(Holder::unwrapKey).map(key -> key.identifier().getPath()).orElse("empty");
        }
        return prefix + name;
    }

    public static void forEachEffect(final PotionContents self, final Consumer<MobEffectInstance> consumer) {
        self.forEachEffect(consumer, 1.0F);
    }

    public static Potion potion(final MobEffectInstance[] effects) {
        return new Potion(null, effects);
    }

    public static ResolvableProfile resolvableProfile(final Optional<String> name, final Optional<java.util.UUID> id,
            final com.mojang.authlib.properties.PropertyMap properties) {
        final java.util.UUID uuid = id.orElseGet(() -> UUIDUtil.createOfflinePlayerUUID(name.orElse("")));
        return ResolvableProfile.createResolved(
                new com.mojang.authlib.GameProfile(uuid, name.orElse(""), properties));
    }

    public static ResolvableProfile resolvableProfile(final com.mojang.authlib.GameProfile profile) {
        return ResolvableProfile.createResolved(profile);
    }

    public static SmithingTemplateItem smithingTemplate(final Component appliesTo, final Component ingredients,
            final Component upgradeDescription, final Component baseSlotDescription, final Component additionsSlotDescription,
            final List<Identifier> baseIcons, final List<Identifier> additionIcons,
            final net.minecraft.world.flag.FeatureFlag[] flags) {
        return new SmithingTemplateItem(appliesTo, ingredients, baseSlotDescription, additionsSlotDescription, baseIcons,
                additionIcons, LegacyHooks.newItemProperties().requiredFeatures(flags));
    }

    public static net.minecraft.world.entity.npc.villager.VillagerProfession villagerProfession(final String name,
            final Predicate<Holder<net.minecraft.world.entity.ai.village.poi.PoiType>> heldJobSite,
            final Predicate<Holder<net.minecraft.world.entity.ai.village.poi.PoiType>> acquirableJobSite,
            final ImmutableSet<Item> requestedItems, final ImmutableSet<Block> secondaryPoi, final SoundEvent workSound) {
        return new net.minecraft.world.entity.npc.villager.VillagerProfession(Component.literal(name), heldJobSite,
                acquirableJobSite, requestedItems, secondaryPoi, workSound, Int2ObjectMaps.emptyMap());
    }

    public static String professionName(final net.minecraft.world.entity.npc.villager.VillagerProfession self) {
        return self.name().getString();
    }

    public static net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData spawnerData(final EntityType<?> type,
            final int weight, final int minCount, final int maxCount) {
        final net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData data =
                new net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData(type,
                        net.minecraft.util.valueproviders.UniformInt.of(minCount, maxCount));
        LegacySpawnWeights.record(data, weight);
        return data;
    }

    public static net.minecraft.world.item.crafting.SmeltingRecipe smeltingRecipe(final String group,
            final net.minecraft.world.item.crafting.CookingBookCategory category, final Ingredient ingredient,
            final ItemStack result, final float experience, final int cookingTime) {
        return new net.minecraft.world.item.crafting.SmeltingRecipe(
                new Recipe.CommonInfo(true),
                new AbstractCookingRecipe.CookingBookInfo(category, group), ingredient,
                ItemStackTemplate.fromNonEmptyStack(result), experience, cookingTime);
    }

    public static net.minecraft.world.item.crafting.StonecutterRecipe stonecutterRecipe(final String group,
            final Ingredient ingredient, final ItemStack result) {
        return new net.minecraft.world.item.crafting.StonecutterRecipe(new Recipe.CommonInfo(true), ingredient,
                ItemStackTemplate.fromNonEmptyStack(result));
    }

    public static net.minecraft.world.item.crafting.CampfireCookingRecipe campfireRecipe(final String group,
            final net.minecraft.world.item.crafting.CookingBookCategory category, final Ingredient ingredient,
            final ItemStack result, final float experience, final int cookingTime) {
        return new net.minecraft.world.item.crafting.CampfireCookingRecipe(new Recipe.CommonInfo(true),
                new AbstractCookingRecipe.CookingBookInfo(category, group), ingredient,
                ItemStackTemplate.fromNonEmptyStack(result), experience, cookingTime);
    }

    public static int getCookingTime(final AbstractCookingRecipe self) {
        return self.cookingTime();
    }

    public static Recipe.CommonInfo commonInfo(final String group) {
        return new Recipe.CommonInfo(true);
    }

    public static String commonInfoBack(final Recipe.CommonInfo info) {
        return "";
    }

    public static net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo craftingBookInfo(
            final net.minecraft.world.item.crafting.CraftingBookCategory category) {
        return new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(category, "");
    }

    public static net.minecraft.world.item.crafting.CraftingBookCategory craftingBookInfoBack(
            final net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo info) {
        return info.category();
    }

    public static net.minecraft.world.item.crafting.AbstractCookingRecipe.CookingBookInfo cookingBookInfo(
            final net.minecraft.world.item.crafting.CookingBookCategory category) {
        return new net.minecraft.world.item.crafting.AbstractCookingRecipe.CookingBookInfo(category, "");
    }

    public static net.minecraft.world.item.crafting.CookingBookCategory cookingBookInfoBack(
            final net.minecraft.world.item.crafting.AbstractCookingRecipe.CookingBookInfo info) {
        return info.category();
    }

    public static ItemStackTemplate itemTemplate(final ItemStack stack) {
        return ItemStackTemplate.fromNonEmptyStack(stack);
    }

    public static ItemStackTemplate itemTemplateFlag(final ItemStack stack, final boolean showNotification) {
        return ItemStackTemplate.fromNonEmptyStack(stack);
    }

    public static ItemStack itemTemplateBack(final ItemStackTemplate template) {
        return template.create();
    }

    public static boolean keepSecondFlag(final java.util.function.Supplier<?> supplier, final boolean flag) {
        return flag;
    }

    public static java.util.function.Supplier<?> supplierBack(final boolean flag) {
        return () -> null;
    }

    public static boolean booleanBack(final boolean flag) {
        return flag;
    }

    public static boolean templateFlagBack(final ItemStackTemplate template) {
        return true;
    }

    public static ItemStack emptyStack() {
        return ItemStack.EMPTY;
    }

    public static Component keepSecondComponent(final Component upgradeDescription, final Component component) {
        return component;
    }

    public static Component upgradeDescriptionBack(final Component component) {
        return component;
    }

    public static Item.Properties flagProperties(final net.minecraft.world.flag.FeatureFlag[] flags) {
        return LegacyHooks.newItemProperties().requiredFeatures(flags);
    }

    public static net.minecraft.world.flag.FeatureFlag[] flagPropertiesBack(final Item.Properties properties) {
        return new net.minecraft.world.flag.FeatureFlag[0];
    }

    public static List<?> ingredientList(final net.minecraft.core.NonNullList<?> ingredients) {
        return ingredients;
    }

    @SuppressWarnings("unchecked")
    public static net.minecraft.core.NonNullList<?> nonNullIngredients(final List<?> ingredients) {
        final net.minecraft.core.NonNullList<Object> out = net.minecraft.core.NonNullList.create();
        out.addAll(ingredients);
        return out;
    }

    public static float getExperience(final AbstractCookingRecipe self) {
        return self.experience();
    }

    public static boolean hasNoItems(final Ingredient self) {
        return self.isEmpty();
    }

    public static void updateCustomEntityTag(final Level level, final Player player, final Entity entity,
            final CustomData data) {
        EntityType.updateCustomEntityTag(level, player, entity,
                TypedEntityData.of(entity.getType(), data.copyTag()));
    }

    private static final class Base {
        static final MethodHandle CLONE = virtual(BlockBehaviour.class, "getCloneItemStack",
                MethodType.methodType(ItemStack.class, LevelReader.class, BlockPos.class, BlockState.class, boolean.class));
        static final MethodHandle ENTITY_INSIDE_VIRTUAL = virtual(BlockBehaviour.class, "entityInside",
                MethodType.methodType(void.class, BlockState.class, Level.class, BlockPos.class, Entity.class,
                        InsideBlockEffectApplier.class, boolean.class));

        static final ClassValue<MethodHandle> UPDATE_SHAPE = special("updateShape",
                MethodType.methodType(BlockState.class, BlockState.class, LevelReader.class, ScheduledTickAccess.class,
                        BlockPos.class, Direction.class, BlockPos.class, BlockState.class, RandomSource.class));
        static final ClassValue<MethodHandle> AFFECT_NEIGHBORS = special("affectNeighborsAfterRemoval",
                MethodType.methodType(void.class, BlockState.class, ServerLevel.class, BlockPos.class, boolean.class));
        static final ClassValue<MethodHandle> CLONE_SPECIAL = special("getCloneItemStack",
                MethodType.methodType(ItemStack.class, LevelReader.class, BlockPos.class, BlockState.class, boolean.class));
        static final ClassValue<MethodHandle> ENTITY_INSIDE = special("entityInside",
                MethodType.methodType(void.class, BlockState.class, Level.class, BlockPos.class, Entity.class,
                        InsideBlockEffectApplier.class, boolean.class));
        static final ClassValue<MethodHandle> NEIGHBOR_CHANGED = special("neighborChanged",
                MethodType.methodType(void.class, BlockState.class, Level.class, BlockPos.class, Block.class,
                        Orientation.class, boolean.class));
        static final ClassValue<MethodHandle> PERFORM_BONEMEAL = special("performBonemeal",
                MethodType.methodType(void.class, ServerLevel.class, RandomSource.class, BlockPos.class, BlockState.class,
                        BonemealSource.class));
        static final ClassValue<MethodHandle> ITEM_ON_CRAFTED = special(Item.class, "onCraftedBy",
                MethodType.methodType(void.class, ItemStack.class, Player.class));
        static final ClassValue<MethodHandle> RELEASE_USING = special(Item.class, "releaseUsing",
                MethodType.methodType(boolean.class, ItemStack.class, Level.class, LivingEntity.class, int.class));
        static final ClassValue<MethodHandle> TELEPORT_TO = special("teleportTo",
                MethodType.methodType(boolean.class, ServerLevel.class, double.class, double.class, double.class,
                        Set.class, float.class, float.class, boolean.class));
        static final ClassValue<MethodHandle> EFFECT_TICK = special("applyEffectTick",
                MethodType.methodType(boolean.class, ServerLevel.class, LivingEntity.class, int.class));
        static final ClassValue<MethodHandle> INSTANTANEOUS = special("applyInstantaneousEffect",
                MethodType.methodType(void.class, ServerLevel.class, Entity.class, Entity.class, LivingEntity.class,
                        int.class, double.class));
        static final ClassValue<MethodHandle> ASSEMBLE = special("assemble",
                MethodType.methodType(ItemStack.class, RecipeInput.class));
        static final ClassValue<MethodHandle> CRAFTING_ASSEMBLE = special("assemble",
                MethodType.methodType(ItemStack.class, CraftingInput.class));
        static final ClassValue<MethodHandle> INVENTORY_TICK = special("inventoryTick",
                MethodType.methodType(void.class, ItemStack.class, ServerLevel.class, Entity.class, EquipmentSlot.class));

        private static ClassValue<MethodHandle> special(final String name, final MethodType type) {
            return new ClassValue<>() {
                @Override
                protected MethodHandle computeValue(final Class<?> self) {
                    return LegacyCallbackHooks.base(self, name, type);
                }
            };
        }

        private static ClassValue<MethodHandle> special(final Class<?> owner, final String name, final MethodType type) {
            return new ClassValue<>() {
                @Override
                protected MethodHandle computeValue(final Class<?> self) {
                    return LegacyCallbackHooks.base(self, name, type);
                }
            };
        }
    }
}
