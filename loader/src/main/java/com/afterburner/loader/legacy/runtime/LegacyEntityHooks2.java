package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

public final class LegacyEntityHooks2 {
    private static final double INSIDE_EPSILON = 1.0E-7;

    private LegacyEntityHooks2() {
    }

    public static ResourceKey<LootTable> lootTable(final LivingEntity self) {
        if (self instanceof Mob mob) {
            return mob.getLootTable().orElse(null);
        }
        return self.getType().getDefaultLootTable().orElse(null);
    }

    public static boolean isInWaterOrBubble(final Entity self) {
        return self.isInWater() || self.level().getBlockState(self.blockPosition()).is(Blocks.BUBBLE_COLUMN);
    }

    public static boolean updateInWaterState(final Entity self) {
        return self.isInWater();
    }

    public static void tryCheckInsideBlocks(final Entity self) {
        checkInsideBlocks(self);
    }

    public static void checkInsideBlocks(final Entity self) {
        final AABB box = self.getBoundingBox();
        final BlockPos min = BlockPos.containing(box.minX + INSIDE_EPSILON, box.minY + INSIDE_EPSILON,
                box.minZ + INSIDE_EPSILON);
        final BlockPos max = BlockPos.containing(box.maxX - INSIDE_EPSILON, box.maxY - INSIDE_EPSILON,
                box.maxZ - INSIDE_EPSILON);
        if (!self.level().hasChunksAt(min, max)) {
            return;
        }
        for (final BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!self.isAlive()) {
                return;
            }
            final BlockState state = self.level().getBlockState(pos);
            state.entityInside(self.level(), pos, self, InsideBlockEffectApplier.NOOP, false);
            if (ON_INSIDE_BLOCK != null) {
                LegacyEntityHooks.call(() -> {
                    ON_INSIDE_BLOCK.invoke(self, state);
                    return null;
                });
            }
        }
    }

    private static final MethodHandle ON_INSIDE_BLOCK = handle(Entity.class, "onInsideBlock",
            MethodType.methodType(void.class, BlockState.class));

    public static ListTag newDoubleList(final double... values) {
        final ListTag list = new ListTag();
        for (final double value : values) {
            list.add(DoubleTag.valueOf(value));
        }
        return list;
    }

    public static boolean killedEntity(final Entity self, final ServerLevel level, final LivingEntity killed) {
        return self.killedEntity(level, killed, level.damageSources().genericKill());
    }

    public static boolean randomTeleport(final LivingEntity self, final double x, final double y, final double z,
            final boolean teleport) {
        return self.randomTeleport(x, y, z, teleport, state -> true);
    }

    public static SoundEvent eatingSound(final LivingEntity self, final ItemStack stack) {
        return SoundEvents.GENERIC_EAT.value();
    }

    public static double visibilityPercent(final LivingEntity self, final Entity other) {
        return self.getVisibilityPercent(null, other);
    }

    public static void startSleeping(final LivingEntity self, final BlockPos pos) {
        self.startSleeping(pos);
    }

    public static void onEquippedItemBroken(final LivingEntity self, final Item item, final EquipmentSlot slot) {
        self.onEquippedItemBroken(item.getDefaultInstance(), slot);
    }

    public static void dropExperience(final LivingEntity self, final Entity killed) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        LegacyEntityHooks.call(() -> {
            DROP_EXPERIENCE.invoke(self, level, killed);
            return null;
        });
    }

    private static final MethodHandle DROP_EXPERIENCE = LegacyEntityHooks.virtual(LivingEntity.class,
            "dropExperience", MethodType.methodType(void.class, ServerLevel.class, Entity.class));

    public static Iterable<ItemStack> handSlots(final LivingEntity self) {
        return List.of(self.getItemBySlot(EquipmentSlot.MAINHAND), self.getItemBySlot(EquipmentSlot.OFFHAND));
    }

    public static Iterable<ItemStack> allSlots(final LivingEntity self) {
        return com.google.common.collect.Iterables.concat(handSlots(self), armorSlots(self));
    }

    private static Iterable<ItemStack> armorSlots(final LivingEntity self) {
        return List.of(self.getItemBySlot(EquipmentSlot.FEET), self.getItemBySlot(EquipmentSlot.LEGS),
                self.getItemBySlot(EquipmentSlot.CHEST), self.getItemBySlot(EquipmentSlot.HEAD));
    }

    public static CompoundTag shoulderEntityLeft(final Player self) {
        return shoulderTag(self.getShoulderParrotLeft());
    }

    public static CompoundTag shoulderEntityRight(final Player self) {
        return shoulderTag(self.getShoulderParrotRight());
    }

    private static CompoundTag shoulderTag(final Optional<Parrot.Variant> variant) {
        final CompoundTag tag = new CompoundTag();
        if (variant.isPresent()) {
            tag.putString("id", "minecraft:parrot");
            tag.putInt("Variant", variant.get().getId());
        }
        return tag;
    }

    public static void disableShield(final Player self) {
        self.getCooldowns().addCooldown(new ItemStack(Items.SHIELD), 100);
        self.stopUsingItem();
        self.level().broadcastEntityEvent(self, (byte) 30);
    }

    public static com.mojang.authlib.GameProfile playerProfile(final BlockPos pos, final float yRot,
            final com.mojang.authlib.GameProfile profile) {
        return profile;
    }

    public static BlockPos playerPos(final com.mojang.authlib.GameProfile profile) {
        return BlockPos.ZERO;
    }

    public static float playerYRot(final com.mojang.authlib.GameProfile profile) {
        return 0.0F;
    }

    public static com.mojang.authlib.GameProfile playerProfileBack(final com.mojang.authlib.GameProfile profile) {
        return profile;
    }

    public static void removeComponentsFromTag(final BlockEntity self, final ValueOutput output, final MethodHandle old) {
        if (output instanceof TagValueOutput tagOutput) {
            LegacyEntityHooks.call(() -> {
                old.invoke(self, tagOutput.buildResult());
                return null;
            });
        }
    }

    public static void superRemoveComponentsFromTag(final BlockEntity self, final CompoundTag tag) {
    }

    public static void removeComponentsFromTagCall(final BlockEntity self, final CompoundTag tag) {
    }

    public static CompoundTag saveWithId(final BlockEntity self, final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        self.saveWithId(output);
        return output.buildResult();
    }

    public static CompoundTag saveCustomAndMetadata(final BlockEntity self, final HolderLookup.Provider provider) {
        final CompoundTag tag = self.saveCustomOnly(provider);
        final Identifier id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(self.getType());
        if (id != null) {
            tag.putString("id", id.toString());
        }
        final BlockPos pos = self.getBlockPos();
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        return tag;
    }

    public static BlockPos getPosFromTag(final CompoundTag tag) {
        return new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
    }

    public static void saveWithoutId(final Entity self, final ValueOutput output, final MethodHandle old) {
        final CompoundTag tag = liveTag(output);
        LegacyEntityHooks.call(() -> {
            final Object returned = old.invoke(self, tag);
            if (returned instanceof CompoundTag written && written != tag) {
                tag.merge(written);
            }
            return null;
        });
    }

    public static CompoundTag superSaveWithoutId(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = tagOutput(self);
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "saveWithoutId", MethodType.methodType(void.class, ValueOutput.class),
                    output);
            return null;
        });
        tag.merge(output.buildResult());
        return tag;
    }

    public static boolean save(final Entity self, final ValueOutput output, final MethodHandle old) {
        final CompoundTag tag = liveTag(output);
        final boolean saved = (Boolean) LegacyEntityHooks.call(() -> {
            final Object returned = old.invoke(self, tag);
            if (returned instanceof CompoundTag written && written != tag) {
                tag.merge(written);
            }
            return returned instanceof Boolean result && result;
        });
        return saved;
    }

    public static boolean superSave(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = tagOutput(self);
        final boolean saved = (Boolean) LegacyEntityHooks.call(() -> LegacyEntityHooks.invokeBase(self, "save",
                MethodType.methodType(boolean.class, ValueOutput.class), output));
        tag.merge(output.buildResult());
        return saved;
    }

    public static void load(final Entity self, final ValueInput input, final MethodHandle old) {
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag(input));
            return null;
        });
    }

    public static void superLoad(final Entity self, final CompoundTag tag) {
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "load", MethodType.methodType(void.class, ValueInput.class),
                    TagValueInput.create(ProblemReporter.DISCARDING, registries(self), tag));
            return null;
        });
    }

    public static void addChestVehicleSaveData(final ContainerEntity self, final ValueOutput output,
            final MethodHandle old) {
        final CompoundTag tag = liveTag(output);
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag, registries(self.level()));
            return null;
        });
    }

    public static void superAddChestVehicleSaveData(final ContainerEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "addChestVehicleSaveData",
                    MethodType.methodType(void.class, ValueOutput.class), output);
            return null;
        });
        tag.merge(output.buildResult());
    }

    public static void addChestVehicleSaveDataCall(final ContainerEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        self.addChestVehicleSaveData(output);
        tag.merge(output.buildResult());
    }

    public static void readChestVehicleSaveData(final ContainerEntity self, final ValueInput input,
            final MethodHandle old) {
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag(input), input.lookup());
            return null;
        });
    }

    public static void superReadChestVehicleSaveData(final ContainerEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "readChestVehicleSaveData",
                    MethodType.methodType(void.class, ValueInput.class),
                    TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
            return null;
        });
    }

    public static void readChestVehicleSaveDataCall(final ContainerEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        self.readChestVehicleSaveData(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
    }

    public static void addPersistentAngerSaveData(final NeutralMob self, final ValueOutput output,
            final MethodHandle old) {
        final CompoundTag tag = liveTag(output);
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag);
            return null;
        });
    }

    public static void superAddPersistentAngerSaveData(final NeutralMob self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                registries(self.level()));
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "addPersistentAngerSaveData",
                    MethodType.methodType(void.class, ValueOutput.class), output);
            return null;
        });
        tag.merge(output.buildResult());
    }

    public static void addPersistentAngerSaveDataCall(final NeutralMob self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                registries(self.level()));
        self.addPersistentAngerSaveData(output);
        tag.merge(output.buildResult());
    }

    public static void readPersistentAngerSaveData(final NeutralMob self, final Level level, final ValueInput input,
            final MethodHandle old) {
        LegacyEntityHooks.call(() -> {
            old.invoke(self, level, tag(input));
            return null;
        });
    }

    public static void superReadPersistentAngerSaveData(final NeutralMob self, final Level level,
            final CompoundTag tag) {
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "readPersistentAngerSaveData",
                    MethodType.methodType(void.class, Level.class, ValueInput.class), level,
                    TagValueInput.create(ProblemReporter.DISCARDING, registries(level), tag));
            return null;
        });
    }

    public static void readPersistentAngerSaveDataCall(final NeutralMob self, final Level level,
            final CompoundTag tag) {
        self.readPersistentAngerSaveData(level,
                TagValueInput.create(ProblemReporter.DISCARDING, registries(level), tag));
    }

    public static void readLeashData(final Leashable self, final ValueInput input, final MethodHandle old) {
        final Object data = LegacyEntityHooks.call(() -> old.invoke(self, tag(input)));
        self.setLeashData((Leashable.LeashData) data);
    }

    public static Leashable.LeashData superReadLeashData(final Leashable self, final CompoundTag tag) {
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "readLeashData", MethodType.methodType(void.class, ValueInput.class),
                    TagValueInput.create(ProblemReporter.DISCARDING, registries(level(self)), tag));
            return null;
        });
        return self.getLeashData();
    }

    public static Leashable.LeashData readLeashDataCall(final Leashable self, final CompoundTag tag) {
        self.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING, registries(level(self)), tag));
        return self.getLeashData();
    }

    public static void writeLeashData(final Leashable self, final ValueOutput output, final Leashable.LeashData data,
            final MethodHandle old) {
        final CompoundTag tag = liveTag(output);
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag, data);
            return null;
        });
    }

    public static void superWriteLeashData(final Leashable self, final CompoundTag tag,
            final Leashable.LeashData data) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                registries(level(self)));
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "writeLeashData",
                    MethodType.methodType(void.class, ValueOutput.class, Leashable.LeashData.class), output, data);
            return null;
        });
        tag.merge(output.buildResult());
    }

    public static void writeLeashDataCall(final Leashable self, final CompoundTag tag,
            final Leashable.LeashData data) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                registries(level(self)));
        self.writeLeashData(output, data);
        tag.merge(output.buildResult());
    }

    public static float[] handDropChances(final Mob self) {
        return new float[] {self.getDropChances().byEquipment(EquipmentSlot.MAINHAND),
                self.getDropChances().byEquipment(EquipmentSlot.OFFHAND)};
    }

    public static float[] armorDropChances(final Mob self) {
        return new float[] {self.getDropChances().byEquipment(EquipmentSlot.FEET),
                self.getDropChances().byEquipment(EquipmentSlot.LEGS),
                self.getDropChances().byEquipment(EquipmentSlot.CHEST),
                self.getDropChances().byEquipment(EquipmentSlot.HEAD)};
    }

    public static void setHandDropChances(final Mob self, final float[] values) {
        if (values.length > 0) {
            self.setDropChance(EquipmentSlot.MAINHAND, values[0]);
        }
        if (values.length > 1) {
            self.setDropChance(EquipmentSlot.OFFHAND, values[1]);
        }
    }

    public static void setArmorDropChances(final Mob self, final float[] values) {
        final EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        for (int i = 0; i < slots.length && i < values.length; i++) {
            self.setDropChance(slots[i], values[i]);
        }
    }

    public static void setBodyArmorItem(final Mob self, final ItemStack stack) {
        self.setItemSlot(EquipmentSlot.BODY, stack);
    }

    public static boolean shouldDespawnInPeaceful(final Mob self) {
        return !self.getType().isAllowedInPeaceful();
    }

    public static int radiusToInt(final float radius) {
        return Math.round(radius);
    }

    public static float radiusToFloat(final int radius) {
        return radius;
    }

    public static void dropLeash(final Mob self, final boolean dropLead, final boolean broadcast) {
        LegacyEntityHooks.call(() -> {
            LEASH_DROP.invoke(self, dropLead, broadcast);
            return null;
        });
        if (self.getLeashData() == null) {
            self.clearHome();
        }
    }

    private static final MethodHandle LEASH_DROP = staticHandle(Leashable.class, "dropLeash",
            MethodType.methodType(void.class, Entity.class, boolean.class, boolean.class));

    public static boolean onlyOpCanSetNbt(final Entity self) {
        return self.getType().onlyOpCanSetNbt();
    }

    public static boolean blockEntityOnlyOpCanSetNbt(final BlockEntity self) {
        return self.getType().onlyOpCanSetNbt();
    }

    public static void readInventoryFromTag(final net.minecraft.world.entity.npc.InventoryCarrier self,
            final ValueInput input, final MethodHandle old) {
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag(input), input.lookup());
            return null;
        });
    }

    public static void superReadInventoryFromTag(final net.minecraft.world.entity.npc.InventoryCarrier self,
            final CompoundTag tag, final HolderLookup.Provider provider) {
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "readInventoryFromTag",
                    MethodType.methodType(void.class, ValueInput.class),
                    TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
            return null;
        });
    }

    public static void readInventoryFromTagCall(final net.minecraft.world.entity.npc.InventoryCarrier self,
            final CompoundTag tag, final HolderLookup.Provider provider) {
        self.readInventoryFromTag(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
    }

    public static void writeInventoryToTag(final net.minecraft.world.entity.npc.InventoryCarrier self,
            final ValueOutput output, final MethodHandle old) {
        final CompoundTag tag = liveTag(output);
        LegacyEntityHooks.call(() -> {
            old.invoke(self, tag, registries(level(self)));
            return null;
        });
    }

    public static void superWriteInventoryToTag(final net.minecraft.world.entity.npc.InventoryCarrier self,
            final CompoundTag tag, final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        LegacyEntityHooks.call(() -> {
            LegacyEntityHooks.invokeBase(self, "writeInventoryToTag",
                    MethodType.methodType(void.class, ValueOutput.class), output);
            return null;
        });
        tag.merge(output.buildResult());
    }

    public static void writeInventoryToTagCall(final net.minecraft.world.entity.npc.InventoryCarrier self,
            final CompoundTag tag, final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        self.writeInventoryToTag(output);
        tag.merge(output.buildResult());
    }

    private static CompoundTag liveTag(final ValueOutput output) {
        return output instanceof TagValueOutput tagOutput ? tagOutput.buildResult() : new CompoundTag();
    }

    private static TagValueOutput tagOutput(final Entity self) {
        return TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries(self));
    }

    private static HolderLookup.Provider registries(final Entity self) {
        return registries(self.level());
    }

    private static HolderLookup.Provider registries(final Level level) {
        return level.registryAccess();
    }

    private static Level level(final Leashable self) {
        return self instanceof Entity entity ? entity.level() : null;
    }

    private static Level level(final net.minecraft.world.entity.npc.InventoryCarrier self) {
        return self instanceof Entity entity ? entity.level() : null;
    }

    static CompoundTag tag(final ValueInput input) {
        if (input instanceof TagValueInput tagInput && TAG_VALUE_INPUT != null) {
            return (CompoundTag) LegacyEntityHooks.call(() -> TAG_VALUE_INPUT.invoke(tagInput));
        }
        return new CompoundTag();
    }

    private static final MethodHandle TAG_VALUE_INPUT = fieldGetter(TagValueInput.class, "input", CompoundTag.class);

    private static MethodHandle fieldGetter(final Class<?> owner, final String name, final Class<?> type) {
        try {
            return java.lang.invoke.MethodHandles.privateLookupIn(owner, java.lang.invoke.MethodHandles.lookup())
                    .findGetter(owner, name, type);
        } catch (final IllegalAccessException | NoSuchFieldException e) {
            return null;
        }
    }

    private static MethodHandle handle(final Class<?> owner, final String name, final MethodType type) {
        try {
            return java.lang.invoke.MethodHandles.privateLookupIn(owner, java.lang.invoke.MethodHandles.lookup())
                    .findVirtual(owner, name, type);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    private static MethodHandle staticHandle(final Class<?> owner, final String name, final MethodType type) {
        try {
            return java.lang.invoke.MethodHandles.privateLookupIn(owner, java.lang.invoke.MethodHandles.lookup())
                    .findStatic(owner, name, type);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }
}
