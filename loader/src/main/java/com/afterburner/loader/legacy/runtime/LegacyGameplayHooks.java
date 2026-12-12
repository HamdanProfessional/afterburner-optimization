package com.afterburner.loader.legacy.runtime;

import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;

public final class LegacyGameplayHooks {
    private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/Legacy");
    private static final String SAVED_DATA_PREFIX = "../";

    private LegacyGameplayHooks() {
    }

    public static SavedDataStorage savedDataStorage(final File folder, final DataFixer fixer,
            final HolderLookup.Provider registries) {
        final SavedDataStorage storage = new SavedDataStorage(folder.toPath(), fixer, registries);
        synchronized (SavedDataTypes.PROVIDERS) {
            SavedDataTypes.PROVIDERS.put(storage, registries);
        }
        return storage;
    }

    public static SavedData savedDataComputeIfAbsent(final SavedDataStorage storage,
            final LegacySavedDataFactory<? extends SavedData> factory, final String name) {
        return storage.computeIfAbsent(savedDataType(storage, name, factory));
    }

    public static SavedData savedDataGet(final SavedDataStorage storage,
            final LegacySavedDataFactory<? extends SavedData> factory, final String name) {
        return storage.get(savedDataType(storage, name, factory));
    }

    public static void savedDataSet(final SavedDataStorage storage, final String name, final SavedData data) {
        storage.set(savedDataType(storage, name, null), data);
    }

    public static void savedDataSave(final SavedData data, final File file, final HolderLookup.Provider provider) {
        final CompoundTag root = new CompoundTag();
        root.put("data", savedDataTag(data, provider));
        NbtUtils.addCurrentDataVersion(root);
        try {
            NbtIo.writeCompressed(root, file.toPath());
        } catch (final IOException e) {
            LOGGER.error("Could not save data {}", file, e);
        }
    }

    public static CompoundTag savedDataSaveTag(final SavedData data, final CompoundTag tag,
            final HolderLookup.Provider provider) {
        final MethodHandle save = SavedDataSave.HANDLES.get(data.getClass());
        if (save == null) {
            return tag;
        }
        return (CompoundTag) call(() -> save.invoke(data, tag, provider));
    }

    public static File savedDataFolder(final SavedDataStorage storage) {
        try {
            return ((java.nio.file.Path) SavedDataFolder.FIELD.get(storage)).toFile();
        } catch (final IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    private static final class SavedDataFolder {
        private static final java.lang.reflect.Field FIELD = find();

        private SavedDataFolder() {
        }

        private static java.lang.reflect.Field find() {
            try {
                final java.lang.reflect.Field field = SavedDataStorage.class.getDeclaredField("dataFolder");
                field.setAccessible(true);
                return field;
            } catch (final NoSuchFieldException | RuntimeException e) {
                return null;
            }
        }
    }

    private static CompoundTag savedDataTag(final SavedData data, final HolderLookup.Provider provider) {
        final MethodHandle save = SavedDataSave.HANDLES.get(data.getClass());
        if (save == null) {
            return new CompoundTag();
        }
        return (CompoundTag) call(() -> save.invoke(data, new CompoundTag(), provider));
    }

    private static final class SavedDataSave {
        private static final ClassValue<MethodHandle> HANDLES = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                try {
                    return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findVirtual(type, "save",
                            MethodType.methodType(CompoundTag.class, CompoundTag.class, HolderLookup.Provider.class));
                } catch (final IllegalAccessException | NoSuchMethodException e) {
                    return null;
                }
            }
        };
    }

    private static final class SavedDataTypes {
        private static final Map<SavedDataStorage, Map<String, Cached>> BY_STORAGE = new WeakHashMap<>();
        private static final Map<SavedDataStorage, HolderLookup.Provider> PROVIDERS = new WeakHashMap<>();

        private SavedDataTypes() {
        }

        private static HolderLookup.Provider provider(final SavedDataStorage storage) {
            synchronized (PROVIDERS) {
                final HolderLookup.Provider provider = PROVIDERS.get(storage);
                return provider == null ? net.minecraft.core.RegistryAccess.EMPTY : provider;
            }
        }

        private record Cached(SavedDataType<SavedData> type, FactorySlot slot) {
        }
    }

    private static final class FactorySlot {
        private volatile LegacySavedDataFactory<? extends SavedData> factory;

        DataFixTypes dataFixType() {
            final LegacySavedDataFactory<? extends SavedData> current = factory;
            return current == null ? null : current.type();
        }
    }

    @SuppressWarnings("unchecked")
    private static SavedDataType<SavedData> savedDataType(final SavedDataStorage storage, final String name,
            final LegacySavedDataFactory<? extends SavedData> factory) {
        synchronized (SavedDataTypes.BY_STORAGE) {
            final Map<String, SavedDataTypes.Cached> byName = SavedDataTypes.BY_STORAGE.computeIfAbsent(storage,
                    key -> new HashMap<>());
            final SavedDataTypes.Cached cached = byName.computeIfAbsent(name, key -> {
                final FactorySlot slot = new FactorySlot();
                return new SavedDataTypes.Cached(newType(storage, key, slot), slot);
            });
            if (factory != null) {
                cached.slot().factory = factory;
            }
            return cached.type();
        }
    }

    private static SavedDataType<SavedData> newType(final SavedDataStorage storage, final String name,
            final FactorySlot slot) {
        return new SavedDataType<>(savedDataId(name), () -> {
            final LegacySavedDataFactory<? extends SavedData> factory = slot.factory;
            if (factory == null) {
                throw new IllegalStateException("No 1.21 SavedData factory was given for " + name);
            }
            return factory.constructor().get();
        }, savedDataCodec(slot, SavedDataTypes.provider(storage)), slot.dataFixType());
    }

    @SuppressWarnings("unchecked")
    private static Codec<SavedData> savedDataCodec(final FactorySlot slot, final HolderLookup.Provider provider) {
        final LegacySavedDataFactory<? extends SavedData> current = slot.factory;
        if (current == null) {
            return writeOnlyCodec(provider);
        }
        final LegacySavedDataFactory<SavedData> factory = (LegacySavedDataFactory<SavedData>) current;
        return CompoundTag.CODEC.xmap(tag -> factory.deserializer().apply(tag, provider),
                data -> savedDataTag(data, provider));
    }

    private static Codec<SavedData> writeOnlyCodec(final HolderLookup.Provider provider) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<SavedData, T>> decode(final DynamicOps<T> ops, final T input) {
                return DataResult.error(() -> "No 1.21 SavedData factory was given for this data yet");
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T> DataResult<T> encode(final SavedData input, final DynamicOps<T> ops, final T prefix) {
                if (!(ops instanceof NbtOps)) {
                    return DataResult.error(() -> "SavedData only writes NBT");
                }
                return DataResult.success((T) savedDataTag(input, provider));
            }
        };
    }

    private static Identifier savedDataId(final String name) {
        final String trimmed = name.startsWith("/") ? name.substring(1) : name;
        final Identifier exact = Identifier.tryParse("minecraft:" + SAVED_DATA_PREFIX + trimmed);
        if (exact != null) {
            return exact;
        }
        final StringBuilder safe = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            final char c = Character.toLowerCase(trimmed.charAt(i));
            safe.append(c == '/' || c == '.' || c == '_' || c == '-' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9'
                    ? c : '_');
        }
        LOGGER.warn("Saved data name {} is not a valid identifier path; using {}", name, safe);
        return Identifier.fromNamespaceAndPath("minecraft", SAVED_DATA_PREFIX + safe);
    }

    public static net.minecraft.util.context.ContextKeySet.Builder contextKeySetBuilder() {
        return new net.minecraft.util.context.ContextKeySet.Builder();
    }

    public static boolean contextKeySetAllows(final net.minecraft.util.context.ContextKeySet set,
            final net.minecraft.util.context.ContextKey<?> key) {
        return set.allowed().contains(key);
    }

    public static Object lootParam(final LootParams params, final net.minecraft.util.context.ContextKey<?> key) {
        return params.contextMap().getOrThrow(key);
    }

    public static Object lootParamOptional(final LootParams params, final net.minecraft.util.context.ContextKey<?> key) {
        return params.contextMap().get(key);
    }

    public static boolean lootParamHas(final LootParams params, final net.minecraft.util.context.ContextKey<?> key) {
        return params.contextMap().has(key);
    }

    public static net.minecraft.world.level.storage.loot.ValidationContext validationSetParams(
            final net.minecraft.world.level.storage.loot.ValidationContext self,
            final net.minecraft.util.context.ContextKeySet set) {
        try {
            return new net.minecraft.world.level.storage.loot.ValidationContext(self.reporter(), set, self.resolver());
        } catch (final RuntimeException e) {
            return new net.minecraft.world.level.storage.loot.ValidationContext(self.reporter(), set);
        }
    }

    public static net.minecraft.world.level.storage.loot.ValidationContext validationEnterElement(
            final net.minecraft.world.level.storage.loot.ValidationContext self, final String name,
            final net.minecraft.resources.ResourceKey<?> key) {
        return self.forField(name).enterElement(() -> name, key);
    }

    public static void appendHoverText(final Item self, final ItemStack stack, final Item.TooltipContext context,
            final TooltipDisplay display, final Consumer<Component> consumer, final TooltipFlag flag,
            final MethodHandle old) {
        final List<Component> lines = new ArrayList<>();
        call(() -> {
            old.invoke(self, stack, context, lines, flag);
            return null;
        });
        for (final Component line : lines) {
            if (line != null) {
                consumer.accept(line);
            }
        }
    }

    public static void superAppendHoverText(final Item self, final ItemStack stack, final Item.TooltipContext context,
            final List<Component> lines, final TooltipFlag flag) {
        final MethodHandle base = AppendHoverText.BASE.get(self.getClass());
        if (base != null) {
            call(() -> base.invoke(self, stack, context, TooltipDisplay.DEFAULT, (Consumer<Component>) lines::add, flag));
        }
    }

    public static void superBlockItemAppendHoverText(final BlockItem self, final ItemStack stack,
            final Item.TooltipContext context, final List<Component> lines, final TooltipFlag flag) {
        superAppendHoverText(self, stack, context, lines, flag);
        blockAppendHoverText(self.getBlock(), stack, context, lines, flag);
    }

    public static void superBlockAppendHoverText(final Block self, final ItemStack stack,
            final Item.TooltipContext context, final List<Component> lines, final TooltipFlag flag) {
    }

    public static void blockAppendHoverText(final Block block, final ItemStack stack, final Item.TooltipContext context,
            final List<Component> lines, final TooltipFlag flag) {
        final MethodHandle old = AppendHoverText.BLOCK.get(block.getClass());
        if (old != null) {
            call(() -> {
                old.invoke(block, stack, context, lines, flag);
                return null;
            });
        }
    }

    public static void itemAppendHoverText(final Item item, final ItemStack stack, final Item.TooltipContext context,
            final List<Component> lines, final TooltipFlag flag) {
        item.appendHoverText(stack, context, TooltipDisplay.DEFAULT, (Consumer<Component>) lines::add, flag);
    }

    public static void bannerHoverText(final ItemStack stack, final List<Component> lines) {
        final net.minecraft.world.level.block.entity.BannerPatternLayers patterns =
                stack.get(DataComponents.BANNER_PATTERNS);
        if (patterns == null) {
            return;
        }
        final List<net.minecraft.world.level.block.entity.BannerPatternLayers.Layer> layers = patterns.layers();
        for (int i = 0; i < Math.min(layers.size(), 6); i++) {
            lines.add(layers.get(i).description().withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    private static final class AppendHoverText {
        private static final MethodType OLD = MethodType.methodType(void.class, ItemStack.class,
                Item.TooltipContext.class, List.class, TooltipFlag.class);

        private static final ClassValue<MethodHandle> BLOCK = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                return find(type, "appendHoverText", OLD);
            }
        };

        private static final ClassValue<MethodHandle> BASE = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                final Class<?> caller = translatedCaller(type);
                Class<?> base = caller.getSuperclass();
                final MethodType type5 = MethodType.methodType(void.class, ItemStack.class, Item.TooltipContext.class,
                        TooltipDisplay.class, Consumer.class, TooltipFlag.class);
                while (base != null && !declares(base, "appendHoverText", type5)) {
                    base = base.getSuperclass();
                }
                if (base == null) {
                    return null;
                }
                try {
                    return MethodHandles.privateLookupIn(caller, MethodHandles.lookup()).findSpecial(base,
                            "appendHoverText", type5, caller);
                } catch (final IllegalAccessException | NoSuchMethodException e) {
                    return null;
                }
            }
        };
    }

    public static float fallDistance(final BlockEvent.FarmlandTrampleEvent event) {
        return (float) event.getFallDistance();
    }

    public static void swing(final LivingEntity entity, final InteractionHand hand) {
        entity.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    public static void swing(final LivingEntity entity, final InteractionHand hand, final boolean sendToSelf) {
        entity.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, sendToSelf);
    }

    public static DyeColor dyeColor(final DyeItem item) {
        return DyeColor.getColor(new ItemStack(item));
    }

    public static boolean blocksMotion(final BlockBehaviour.BlockStateBase state) {
        final Block block = state.getBlock();
        return block != Blocks.COBWEB && block != Blocks.BAMBOO_SAPLING && state.isSolid();
    }

    public static boolean hurtServer(final Entity self, final ServerLevel level, final net.minecraft.world.damagesource.DamageSource source,
            final float amount, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, source, amount));
    }

    public static boolean superHurt(final Entity self, final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        final MethodHandle base = Hurt.BASE.get(self.getClass());
        if (base != null && self.level() instanceof ServerLevel server) {
            return (Boolean) call(() -> base.invoke(self, server, source, amount));
        }
        if (!Hurt.invulnerableTo(self, source)) {
            Hurt.markHurt(self);
        }
        return false;
    }

    public static boolean hurtServerDefault(final Entity self, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!Hurt.invulnerableTo(self, source)) {
            Hurt.markHurt(self);
        }
        return false;
    }

    private static net.minecraft.world.entity.player.Player player(final Entity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player player ? player : null;
    }

    public static boolean canPlaceLiquid(final net.minecraft.world.level.block.LiquidBlockContainer self, final LivingEntity entity,
            final net.minecraft.world.level.BlockGetter level, final net.minecraft.core.BlockPos pos,
            final net.minecraft.world.level.block.state.BlockState state, final net.minecraft.world.level.material.Fluid fluid,
            final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, player(entity), level, pos, state, fluid));
    }

    public static net.minecraft.world.item.ItemStack pickupBlock(final net.minecraft.world.level.block.BucketPickup self,
            final LivingEntity entity, final net.minecraft.world.level.LevelAccessor level, final net.minecraft.core.BlockPos pos,
            final net.minecraft.world.level.block.state.BlockState state, final MethodHandle old) {
        return (net.minecraft.world.item.ItemStack) call(() -> old.invoke(self, player(entity), level, pos, state));
    }

    public static void levelEvent(final net.minecraft.world.level.LevelAccessor self, final Entity entity, final int type,
            final net.minecraft.core.BlockPos pos, final int data, final MethodHandle old) {
        call(() -> {
            old.invoke(self, player(entity), type, pos, data);
            return null;
        });
    }

    public static void playSound(final net.minecraft.world.level.LevelAccessor self, final Entity entity,
            final net.minecraft.core.BlockPos pos, final net.minecraft.sounds.SoundEvent sound,
            final net.minecraft.sounds.SoundSource source, final float volume, final float pitch, final MethodHandle old) {
        call(() -> {
            old.invoke(self, player(entity), pos, sound, source, volume, pitch);
            return null;
        });
    }

    public static void playSeededSound(final net.minecraft.world.level.Level self, final Entity entity, final double x,
            final double y, final double z, final Holder<net.minecraft.sounds.SoundEvent> sound,
            final net.minecraft.sounds.SoundSource source, final float volume, final float pitch, final long seed,
            final MethodHandle old) {
        call(() -> {
            old.invoke(self, player(entity), x, y, z, sound, source, volume, pitch, seed);
            return null;
        });
    }

    public static void playSeededSoundEvent(final net.minecraft.world.level.Level self, final Entity entity, final double x,
            final double y, final double z, final net.minecraft.sounds.SoundEvent sound,
            final net.minecraft.sounds.SoundSource source, final float volume, final float pitch, final long seed,
            final MethodHandle old) {
        call(() -> {
            old.invoke(self, player(entity), x, y, z, sound, source, volume, pitch, seed);
            return null;
        });
    }

    public static void playSeededSoundAt(final net.minecraft.world.level.Level self, final Entity entity, final Entity at,
            final Holder<net.minecraft.sounds.SoundEvent> sound, final net.minecraft.sounds.SoundSource source,
            final float volume, final float pitch, final long seed, final MethodHandle old) {
        call(() -> {
            old.invoke(self, player(entity), at, sound, source, volume, pitch, seed);
            return null;
        });
    }

    private static final class Hurt {
        private static final MethodType SERVER = MethodType.methodType(boolean.class, ServerLevel.class,
                net.minecraft.world.damagesource.DamageSource.class, float.class);

        private static final ClassValue<MethodHandle> BASE = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                final Class<?> caller = translatedCaller(type);
                Class<?> base = caller.getSuperclass();
                while (base != null && !declares(base, "hurtServer", SERVER)) {
                    base = base.getSuperclass();
                }
                if (base == null || base == Entity.class) {
                    return null;
                }
                try {
                    return MethodHandles.privateLookupIn(caller, MethodHandles.lookup()).findSpecial(base, "hurtServer",
                            SERVER, caller);
                } catch (final IllegalAccessException | NoSuchMethodException e) {
                    return null;
                }
            }
        };

        private static final MethodHandle MARK_HURT = entityMethod("markHurt", MethodType.methodType(void.class));
        private static final MethodHandle INVULNERABLE_TO = entityMethod("isInvulnerableToBase",
                MethodType.methodType(boolean.class, net.minecraft.world.damagesource.DamageSource.class));

        private static void markHurt(final Entity self) {
            if (MARK_HURT != null) {
                call(() -> {
                    MARK_HURT.invoke(self);
                    return null;
                });
            }
        }

        private static boolean invulnerableTo(final Entity self, final net.minecraft.world.damagesource.DamageSource source) {
            if (INVULNERABLE_TO == null) {
                return false;
            }
            return (Boolean) call(() -> INVULNERABLE_TO.invoke(self, source));
        }
    }

    private static MethodHandle entityMethod(final String name, final MethodType type) {
        try {
            return MethodHandles.privateLookupIn(Entity.class, MethodHandles.lookup()).findVirtual(Entity.class, name, type);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    public static TeleportTransition teleportTransition(final ServerLevel level, final Vec3 position,
            final Vec3 deltaMovement, final float yRot, final float xRot, final boolean missingRespawnBlock,
            final TeleportTransition.PostTeleportTransition post) {
        return new TeleportTransition(level, position, deltaMovement, yRot, xRot, missingRespawnBlock, false, Set.<Relative>of(),
                post);
    }

    public static NonNullList<Ingredient> recipeIngredients(final Recipe<?> recipe) {
        final MethodHandle own = Recipes.INGREDIENTS.get(recipe.getClass());
        if (own != null) {
            return (NonNullList<Ingredient>) call(() -> own.invoke(recipe));
        }
        if (recipe instanceof ShapedRecipe shaped) {
            final NonNullList<Ingredient> out = NonNullList.create();
            for (final Optional<Ingredient> ingredient : shaped.getIngredients()) {
                out.add(ingredient.orElseGet(LegacyGameHooks::emptyIngredient));
            }
            return out;
        }
        if (recipe instanceof SingleItemRecipe single) {
            final NonNullList<Ingredient> out = NonNullList.create();
            out.add(single.input());
            return out;
        }
        if (recipe instanceof ShapelessRecipe shapeless) {
            final NonNullList<Ingredient> out = NonNullList.create();
            out.addAll(shapeless.placementInfo().ingredients());
            return out;
        }
        return NonNullList.create();
    }

    public static ItemStack recipeResultItem(final Recipe<?> recipe, final HolderLookup.Provider provider) {
        final MethodHandle own = Recipes.RESULTS.get(recipe.getClass());
        if (own != null) {
            return (ItemStack) call(() -> own.invoke(recipe, provider));
        }
        final ItemStackTemplate result = Recipes.resultTemplate(recipe);
        return result == null ? ItemStack.EMPTY : result.create();
    }

    private static final class Recipes {
        private static final ClassValue<MethodHandle> INGREDIENTS = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                return find(type, "getIngredients", MethodType.methodType(NonNullList.class));
            }
        };

        private static final ClassValue<MethodHandle> RESULTS = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                return find(type, "getResultItem", MethodType.methodType(ItemStack.class, HolderLookup.Provider.class));
            }
        };

        private static final ClassValue<java.lang.reflect.Field> RESULT_FIELDS = new ClassValue<>() {
            @Override
            protected java.lang.reflect.Field computeValue(final Class<?> type) {
                for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
                    try {
                        final java.lang.reflect.Field field = current.getDeclaredField("result");
                        if (field.getType() == ItemStackTemplate.class) {
                            field.setAccessible(true);
                            return field;
                        }
                    } catch (final NoSuchFieldException | RuntimeException e) {
                    }
                }
                return null;
            }
        };

        private static ItemStackTemplate resultTemplate(final Recipe<?> recipe) {
            final java.lang.reflect.Field field = RESULT_FIELDS.get(recipe.getClass());
            if (field == null) {
                return null;
            }
            try {
                return (ItemStackTemplate) field.get(recipe);
            } catch (final IllegalAccessException e) {
                return null;
            }
        }
    }

    public static <T> Codec<net.minecraft.world.item.enchantment.ConditionalEffect<T>> conditionalEffectCodec(
            final Codec<T> codec, final net.minecraft.util.context.ContextKeySet params) {
        return net.minecraft.world.item.enchantment.ConditionalEffect.codec(codec);
    }

    public static Optional<com.mojang.authlib.GameProfile> profileByName(
            final net.minecraft.server.players.CachedUserNameToIdResolver resolver, final String name) {
        return resolver.get(name).map(LegacyGameplayHooks::gameProfile);
    }

    public static Optional<com.mojang.authlib.GameProfile> profileById(
            final net.minecraft.server.players.CachedUserNameToIdResolver resolver, final java.util.UUID id) {
        return resolver.get(id).map(LegacyGameplayHooks::gameProfile);
    }

    public static void addProfile(final net.minecraft.server.players.CachedUserNameToIdResolver resolver,
            final com.mojang.authlib.GameProfile profile) {
        resolver.add(new net.minecraft.server.players.NameAndId(profile));
    }

    public static java.util.concurrent.CompletableFuture<Optional<com.mojang.authlib.GameProfile>> profileAsync(
            final net.minecraft.server.players.CachedUserNameToIdResolver resolver, final String name) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> profileByName(resolver, name));
    }

    public static com.mojang.authlib.GameProfile profileInfo(final Object info) {
        final MethodHandle nameAndId = Profiles.NAME_AND_ID.get(info.getClass());
        if (nameAndId == null) {
            return null;
        }
        final Object value = call(() -> nameAndId.invoke(info));
        return value instanceof net.minecraft.server.players.NameAndId found ? gameProfile(found) : null;
    }

    private static com.mojang.authlib.GameProfile gameProfile(final net.minecraft.server.players.NameAndId nameAndId) {
        return new com.mojang.authlib.GameProfile(nameAndId.id(), nameAndId.name());
    }

    private static final class Profiles {
        private static final ClassValue<MethodHandle> NAME_AND_ID = new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(final Class<?> type) {
                try {
                    return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findVirtual(type, "nameAndId",
                            MethodType.methodType(net.minecraft.server.players.NameAndId.class));
                } catch (final IllegalAccessException | NoSuchMethodException e) {
                    return null;
                }
            }
        };
    }

    private static MethodHandle find(final Class<?> type, final String name, final MethodType type0) {
        try {
            return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findVirtual(type, name, type0);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    private static boolean declares(final Class<?> owner, final String name, final MethodType methodType) {
        try {
            owner.getDeclaredMethod(name, methodType.parameterArray());
            return true;
        } catch (final NoSuchMethodException e) {
            return false;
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

    private static Object call(final LegacyCall callback) {
        try {
            return callback.call();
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
