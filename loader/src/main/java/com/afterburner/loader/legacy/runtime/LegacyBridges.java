package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.stream.Stream;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.BaseCommandBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class LegacyBridges {
    private LegacyBridges() {
    }

    public static boolean isValidBonemealTarget(final BonemealableBlock self, final LevelReader level, final BlockPos pos,
            final BlockState state, final BonemealSource source, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, level, pos, state));
    }

    public static boolean isBonemealSuccess(final BonemealableBlock self, final Level level, final RandomSource random, final BlockPos pos,
            final BlockState state, final BonemealSource source, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, level, random, pos, state));
    }

    public static void performBonemeal(final BonemealableBlock self, final ServerLevel level, final RandomSource random, final BlockPos pos,
            final BlockState state, final BonemealSource source, final MethodHandle old) {
        call(() -> {
            old.invoke(self, level, random, pos, state);
            return null;
        });
    }

    public static void itemHurtEnemy(final Item self, final ItemStack stack, final LivingEntity target,
            final LivingEntity attacker, final MethodHandle old) {
        call(() -> old.invoke(self, stack, target, attacker));
    }

    public static PackMetadataResources openMetadata(final Pack.ResourcesSupplier self, final PackLocationInfo info,
            final MethodHandle old) {
        return (PackMetadataResources) call(() -> old.invoke(self, info));
    }

    public static Stream<PackResources> openResources(final Pack.ResourcesSupplier self, final PackLocationInfo info,
            final Pack.Metadata metadata, final MethodHandle old) {
        return Stream.ofNullable((PackResources) call(() -> old.invoke(self, info, metadata)));
    }

    public static void onUpdated(final BaseCommandBlock self, final ServerLevel level, final MethodHandle old) {
        call(() -> {
            old.invoke(self);
            return null;
        });
    }

    public static ItemStack recipeAssemble(final Recipe<?> self, final RecipeInput input, final MethodHandle old) {
        return (ItemStack) call(() -> old.invoke(self, input, currentRegistries()));
    }

    public static CommandSourceStack createCommandSourceStack(final BaseCommandBlock self, final ServerLevel level,
            final CommandSource source, final MethodHandle old) {
        return (CommandSourceStack) call(() -> old.invoke(self));
    }

    public static boolean canConvertToSource(final FlowingFluid self, final ServerLevel level, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, level));
    }

    public static void blockEntitySaveAdditional(final BlockEntity self, final ValueOutput output, final MethodHandle old) {
        final CompoundTag tag = new CompoundTag();
        call(() -> {
            old.invoke(self, tag, saveRegistries(self));
            return null;
        });
        output.store(WHOLE_TAG, tag);
    }

    public static void blockEntityLoadAdditional(final BlockEntity self, final ValueInput input, final MethodHandle old) {
        call(() -> {
            old.invoke(self, tag(input), input.lookup());
            return null;
        });
    }

    public static void blockEntityHandleUpdateTag(final BlockEntity self, final ValueInput input,
            final HolderLookup.Provider provider, final MethodHandle old) {
        call(() -> {
            old.invoke(self, tag(input), provider);
            return null;
        });
    }

    public static void blockEntityOnDataPacket(final BlockEntity self, final Connection connection, final ValueInput input,
            final HolderLookup.Provider provider, final MethodHandle old) {
        final CompoundTag tag = tag(input);
        final ClientboundBlockEntityDataPacket packet = packet(self, tag);
        if (packet == null) {
            return;
        }
        call(() -> {
            old.invoke(self, connection, packet, provider);
            return null;
        });
    }

    public static void entityAddAdditionalSaveData(final Entity self, final ValueOutput output, final MethodHandle old) {
        final CompoundTag tag = new CompoundTag();
        call(() -> {
            old.invoke(self, tag);
            return null;
        });
        output.store(WHOLE_TAG, tag);
    }

    public static void entityReadAdditionalSaveData(final Entity self, final ValueInput input, final MethodHandle old) {
        call(() -> {
            old.invoke(self, tag(input));
            return null;
        });
    }

    public static void blockEntityLoadWithComponents(final BlockEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        self.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
    }

    public static void blockEntityLoadCustomOnly(final BlockEntity self, final CompoundTag tag, final HolderLookup.Provider provider) {
        self.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
    }

    public static void blockEntityHandleUpdateTagCall(final BlockEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        self.handleUpdateTag(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag), provider);
    }

    public static void blockEntityOnDataPacketCall(final BlockEntity self, final Connection connection,
            final ClientboundBlockEntityDataPacket packet, final HolderLookup.Provider provider) {
        self.onDataPacket(connection, TagValueInput.create(ProblemReporter.DISCARDING, provider, packet.getTag()), provider);
    }

    public static CompoundTag entitySaveWithoutId(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entityRegistries(self));
        self.saveWithoutId(output);
        tag.merge(output.buildResult());
        return tag;
    }

    public static boolean entitySave(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entityRegistries(self));
        final boolean saved = self.save(output);
        tag.merge(output.buildResult());
        return saved;
    }

    public static boolean entitySaveAsPassenger(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entityRegistries(self));
        final boolean saved = self.saveAsPassenger(output);
        tag.merge(output.buildResult());
        return saved;
    }

    public static void entityLoad(final Entity self, final CompoundTag tag) {
        self.load(TagValueInput.create(ProblemReporter.DISCARDING, entityRegistries(self), tag));
    }

    public static void entityAddAdditionalSaveDataTag(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entityRegistries(self));
        call(() -> {
            ENTITY_ADD_ADDITIONAL.get(self.getClass()).invoke(self, output);
            return null;
        });
        tag.merge(output.buildResult());
    }

    public static void entityReadAdditionalSaveDataTag(final Entity self, final CompoundTag tag) {
        call(() -> {
            ENTITY_READ_ADDITIONAL.get(self.getClass()).invoke(self, TagValueInput.create(ProblemReporter.DISCARDING,
                    entityRegistries(self), tag));
            return null;
        });
    }

    public static CompoundTag containerHelperSaveAllItems(final CompoundTag tag, final NonNullList<ItemStack> items,
            final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        ContainerHelper.saveAllItems(output, items);
        tag.merge(output.buildResult());
        return tag;
    }

    public static CompoundTag containerHelperSaveAllItems(final CompoundTag tag, final NonNullList<ItemStack> items,
            final boolean alwaysWrite, final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        ContainerHelper.saveAllItems(output, items, alwaysWrite);
        tag.merge(output.buildResult());
        return tag;
    }

    public static void containerHelperLoadAllItems(final CompoundTag tag, final NonNullList<ItemStack> items,
            final HolderLookup.Provider provider) {
        ContainerHelper.loadAllItems(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag), items);
    }

    public static Tag itemSaveOptional(final ItemStack stack, final HolderLookup.Provider provider) {
        return stack.isEmpty() ? new CompoundTag() : LegacyGameHooks.saveItem(stack, provider);
    }

    public static void blockEntityAddEntityType(final CompoundTag tag, final BlockEntityType<?> type) {
        final TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        BlockEntity.addEntityType(output, type);
        tag.merge(output.buildResult());
    }

    public static void superBlockEntitySaveAdditional(final BlockEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        invokeBase(self, BASE_SAVE_ADDITIONAL, output);
        tag.merge(output.buildResult());
    }

    public static void superBlockEntityLoadAdditional(final BlockEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        invokeBase(self, BASE_LOAD_ADDITIONAL, TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
    }

    public static void superBlockEntityHandleUpdateTag(final BlockEntity self, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        self.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, provider, tag));
    }

    public static void superBlockEntityOnDataPacket(final BlockEntity self, final Connection connection,
            final ClientboundBlockEntityDataPacket packet, final HolderLookup.Provider provider) {
        if (!packet.getTag().isEmpty()) {
            self.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, provider, packet.getTag()));
        }
    }

    public static void superEntityAddAdditionalSaveData(final Entity self, final CompoundTag tag) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entityRegistries(self));
        invokeBase(self, BASE_ENTITY_ADD_ADDITIONAL, output);
        tag.merge(output.buildResult());
    }

    public static void superEntityReadAdditionalSaveData(final Entity self, final CompoundTag tag) {
        invokeBase(self, BASE_ENTITY_READ_ADDITIONAL,
                TagValueInput.create(ProblemReporter.DISCARDING, entityRegistries(self), tag));
    }

    private static HolderLookup.Provider saveRegistries(final BlockEntity self) {
        final Level level = self.getLevel();
        return level != null ? level.registryAccess() : currentRegistries();
    }

    private static HolderLookup.Provider currentRegistries() {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess();
        }
        try {
            return LegacyClient.registryAccess();
        } catch (final LinkageError e) {
            return RegistryAccess.EMPTY;
        }
    }

    private static HolderLookup.Provider entityRegistries(final Entity self) {
        final Level level = self.level();
        return level != null ? level.registryAccess() : RegistryAccess.EMPTY;
    }

    private static final MapCodec<CompoundTag> WHOLE_TAG = new MapCodec<>() {
        @Override
        public <T> Stream<T> keys(final DynamicOps<T> ops) {
            return Stream.empty();
        }

        @Override
        public <T> DataResult<CompoundTag> decode(final DynamicOps<T> ops, final MapLike<T> input) {
            final CompoundTag tag = new CompoundTag();
            input.entries().forEach(entry -> ops.getStringValue(entry.getFirst()).result()
                    .ifPresent(key -> tag.put(key, ops.convertTo(NbtOps.INSTANCE, entry.getSecond()))));
            return DataResult.success(tag);
        }

        @Override
        public <T> RecordBuilder<T> encode(final CompoundTag input, final DynamicOps<T> ops, final RecordBuilder<T> prefix) {
            for (final String key : input.keySet()) {
                prefix.add(key, NbtOps.INSTANCE.convertTo(ops, input.get(key)));
            }
            return prefix;
        }
    };

    private static CompoundTag tag(final ValueInput input) {
        return input.read(WHOLE_TAG).orElseGet(CompoundTag::new);
    }

    private static ClientboundBlockEntityDataPacket packet(final BlockEntity self, final CompoundTag tag) {
        return self.getLevel() == null ? null : ClientboundBlockEntityDataPacket.create(self, (be, registries) -> tag);
    }

    private static void invokeBase(final Object self, final ClassValue<MethodHandle> handles, final Object argument) {
        call(() -> {
            handles.get(self.getClass()).invoke(self, argument);
            return null;
        });
    }

    private static MethodHandle gameVirtual(final Class<?> owner, final String name, final MethodType type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, name, type);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            throw new IllegalStateException("Can't reach " + owner.getName() + "." + name + type, e);
        }
    }

    private static MethodHandle gameSpecial(final Class<?> self, final String name, final MethodType type) {
        final Class<?> caller = translatedCaller(self);
        final Class<?> gameSuper = caller.getSuperclass();
        try {
            return MethodHandles.privateLookupIn(caller, MethodHandles.lookup()).findSpecial(gameSuper, name, type, caller);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            throw new IllegalStateException("Can't reach the 26.3 base " + gameSuper.getName() + "." + name + type, e);
        }
    }

    private static Class<?> translatedCaller(final Class<?> self) {
        Class<?> current = self;
        while (current.getSuperclass() != null && !isGameClass(current.getSuperclass())) {
            current = current.getSuperclass();
        }
        if (current.getSuperclass() == null) {
            throw new IllegalStateException(self.getName() + " has no game superclass");
        }
        return current;
    }

    private static boolean isGameClass(final Class<?> type) {
        final String name = type.getName();
        return name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.") || name.startsWith("com.mojang.");
    }

    private static final ClassValue<MethodHandle> BASE_SAVE_ADDITIONAL = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "saveAdditional", MethodType.methodType(void.class, ValueOutput.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_LOAD_ADDITIONAL = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "loadAdditional", MethodType.methodType(void.class, ValueInput.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_ENTITY_ADD_ADDITIONAL = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "addAdditionalSaveData", MethodType.methodType(void.class, ValueOutput.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_ENTITY_READ_ADDITIONAL = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "readAdditionalSaveData", MethodType.methodType(void.class, ValueInput.class));
        }
    };

    private static final ClassValue<MethodHandle> ENTITY_ADD_ADDITIONAL = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameVirtual(Entity.class, "addAdditionalSaveData", MethodType.methodType(void.class, ValueOutput.class));
        }
    };

    private static final ClassValue<MethodHandle> ENTITY_READ_ADDITIONAL = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameVirtual(Entity.class, "readAdditionalSaveData", MethodType.methodType(void.class, ValueInput.class));
        }
    };

    private static Object call(final LegacyCall call) {
        try {
            return call.call();
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    private interface LegacyCall {
        Object call() throws Throwable;
    }
}
