package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.ProfileLookupCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ProfileResolver;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SignApplicator;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class LegacyTailHooks3 {
    private LegacyTailHooks3() {
    }

    private static final Cache<UUID, CompletableFuture<Optional<GameProfile>>> PROFILES_BY_ID = CacheBuilder.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10)).maximumSize(256).build();
    private static final Cache<String, CompletableFuture<Optional<GameProfile>>> PROFILES_BY_NAME = CacheBuilder.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10)).maximumSize(256).build();

    public static void setSkullOwner(final SkullBlockEntity skull, final ResolvableProfile owner) {
        final DataComponentMap.Builder components = DataComponentMap.builder().addAll(skull.collectComponents());
        components.set(DataComponents.PROFILE, owner);
        skull.applyComponents(components.build(), DataComponentPatch.EMPTY);
        skull.setChanged();
    }

    public static CompletableFuture<Optional<GameProfile>> fetchGameProfile(final UUID id) {
        final ProfileResolver resolver = profileResolver();
        if (resolver == null || id == null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return PROFILES_BY_ID.asMap().computeIfAbsent(id, key -> CompletableFuture.supplyAsync(() -> resolver.fetchById(key), Util.backgroundExecutor()));
    }

    public static CompletableFuture<Optional<GameProfile>> fetchGameProfile(final String name) {
        final ProfileResolver resolver = profileResolver();
        if (resolver == null || name == null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return PROFILES_BY_NAME.asMap().computeIfAbsent(name, key -> CompletableFuture.supplyAsync(() -> resolver.fetchByName(key),
                Util.backgroundExecutor()));
    }

    private static ProfileResolver profileResolver() {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.services().profileResolver();
        }
        return net.minecraftforge.fml.loading.FMLEnvironment.dist == Dist.CLIENT ? LegacyGuiHooks3.clientProfileResolver() : null;
    }

    public static BeehiveBlockEntity.Occupant hiveOccupant(final CustomData data, final int ticksInHive, final int minTicksInHive) {
        final CompoundTag tag = data.copyTag();
        final Identifier id = Identifier.tryParse(tag.getStringOr("id", ""));
        final EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        tag.remove("id");
        return new BeehiveBlockEntity.Occupant(TypedEntityData.of(type != null ? type : net.minecraft.world.entity.EntityTypes.BEE, tag),
                ticksInHive, minTicksInHive);
    }

    public static CustomData hiveEntityData(final BeehiveBlockEntity.Occupant occupant) {
        final TypedEntityData<EntityType<?>> data = occupant.entityData();
        final CompoundTag tag = data.copyTagWithoutId();
        tag.putString("id", EntityType.getKey(data.type()).toString());
        return CustomData.of(tag);
    }

    public static void hiveAddOccupant(final BeehiveBlockEntity hive, final Entity entity) {
        if (entity instanceof Bee bee) {
            hive.addOccupant(bee);
            return;
        }
        if (hive.isFull()) {
            return;
        }
        entity.stopRiding();
        entity.ejectPassengers();
        if (entity instanceof Leashable leashable) {
            leashable.dropLeash();
        }
        hive.storeBee(BeehiveBlockEntity.Occupant.of(entity));
        final Level level = hive.getLevel();
        if (level != null) {
            final BlockPos pos = hive.getBlockPos();
            level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.BEEHIVE_ENTER, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(entity, hive.getBlockState()));
        }
        entity.discard();
        hive.setChanged();
    }

    public static void setSelectedSlot(final net.minecraft.world.entity.player.Inventory inventory, final int slot) {
        inventory.setSelectedSlot(slot);
    }

    public static com.mojang.authlib.minecraft.SessionService serverSessionService(final MinecraftServer server) {
        return server.services().sessionService();
    }

    public static java.util.concurrent.ExecutorService ioPool() {
        return Util.ioPool().service();
    }

    public static net.minecraft.core.RegistryAccess.Frozen reloadableRegistries(final net.minecraft.server.ReloadableServerRegistries.Holder holder) {
        if (holder.lookup() instanceof net.minecraft.core.RegistryAccess.Frozen frozen) {
            return frozen;
        }
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.registryAccess();
    }

    public static net.minecraft.world.item.ItemStack pickedResult(final Entity entity, final net.minecraft.world.phys.HitResult hit) {
        return entity.getPickResult();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Collection<Identifier> reloadableKeys(final ReloadableServerRegistries.Holder holder, final ResourceKey<? extends Registry<?>> registry) {
        final java.util.Optional<?> found = holder.lookup().lookup((ResourceKey) registry);
        if (found.isEmpty()) {
            return List.of();
        }
        final java.util.stream.Stream<? extends ResourceKey<?>> ids = ((HolderLookup.RegistryLookup<?>) found.get()).listElementIds();
        return ids.map(ResourceKey::identifier).toList();
    }

    private static final ClassValue<MethodHandle> SHEAR_BASE = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return LegacyCallbackHooks.base(type, "shear", MethodType.methodType(void.class, ServerLevel.class, SoundSource.class, ItemStack.class));
        }
    };

    public static void shearBridge(final Shearable self, final ServerLevel level, final SoundSource source, final ItemStack tool,
            final MethodHandle old) {
        LegacyCallbackHooks.call(() -> {
            old.invoke(self, source);
            return null;
        });
    }

    public static void shear(final Shearable self, final SoundSource source) {
        if (self instanceof Entity entity && entity.level() instanceof ServerLevel level) {
            self.shear(level, source, ItemStack.EMPTY);
        }
    }

    public static void superShear(final Shearable self, final SoundSource source) {
        if (!(self instanceof Entity entity) || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        final MethodHandle base = SHEAR_BASE.get(self.getClass());
        if (base != null) {
            LegacyCallbackHooks.call(() -> {
                base.invoke(self, level, source, ItemStack.EMPTY);
                return null;
            });
        }
    }

    public static boolean signBridge(final SignApplicator self, final Level level, final SignBlockEntity sign, final SignTextSlot slot,
            final ItemStack stack, final Player player, final MethodHandle old) {
        return (Boolean) LegacyCallbackHooks.call(() -> (boolean) old.invoke(self, level, sign, slot == SignTextSlot.FRONT, player));
    }

    public static void profileFoundBridge(final ProfileLookupCallback self, final String name, final UUID id, final MethodHandle old) {
        LegacyCallbackHooks.call(() -> {
            old.invoke(self, new GameProfile(id, name));
            return null;
        });
    }

    public static void setSpawnBridge(final WritableLevelData self, final LevelData.RespawnData data, final MethodHandle old) {
        LegacyCallbackHooks.call(() -> {
            old.invoke(self, data.pos(), data.yaw());
            return null;
        });
    }

    public static void setSpawn(final WritableLevelData self, final BlockPos pos, final float angle) {
        final LevelData.RespawnData current = self.getRespawnData();
        self.setSpawn(LevelData.RespawnData.of(current.dimension(), pos, angle, current.pitch()));
    }

    public static void dropItemBridge(final BlockAttachedEntity self, final ServerLevel level, final Entity breaker, final MethodHandle old) {
        LegacyCallbackHooks.call(() -> {
            old.invoke(self, breaker);
            return null;
        });
    }

    public static void lerpSizeBridge(final BorderChangeListener self, final WorldBorder border, final double from, final double to,
            final long duration, final long start, final MethodHandle old) {
        LegacyCallbackHooks.call(() -> {
            old.invoke(self, border, from, to, duration);
            return null;
        });
    }

    public static net.minecraft.world.DifficultyInstance serverDifficultyAt(final net.minecraft.world.level.ServerLevelAccessor self,
            final BlockPos pos) {
        return LegacyWorldHooks.currentDifficultyAt(self, pos);
    }

    public static CompletableFuture<ResolvableProfile> resolveProfile(final ResolvableProfile profile) {
        final ProfileResolver resolver = profileResolver();
        if (resolver == null) {
            return CompletableFuture.completedFuture(profile);
        }
        return profile.resolveProfile(resolver).thenApply(ResolvableProfile::createResolved);
    }

    public static final java.util.concurrent.Executor SKULL_EXECUTOR = task -> {
        final java.util.concurrent.Executor main = net.minecraftforge.fml.loading.FMLEnvironment.dist == Dist.CLIENT ? LegacyGuiHooks3.clientExecutor()
                : ServerLifecycleHooks.getCurrentServer();
        if (main != null) {
            main.execute(task);
        }
    };

    public static java.util.concurrent.Executor skullExecutor() {
        return SKULL_EXECUTOR;
    }

    public static com.mojang.authlib.properties.PropertyMap newPropertyMap() {
        return new com.mojang.authlib.properties.PropertyMap(com.google.common.collect.LinkedHashMultimap.create());
    }

    public static net.minecraft.world.entity.decoration.painting.PaintingVariant newPaintingVariant(final int width, final int height,
            final Identifier assetId) {
        return new net.minecraft.world.entity.decoration.painting.PaintingVariant(width, height, assetId,
                Optional.of(net.minecraft.network.chat.Component.translatable(assetId.toLanguageKey("painting", "title"))
                        .withStyle(net.minecraft.ChatFormatting.YELLOW)),
                Optional.of(net.minecraft.network.chat.Component.translatable(assetId.toLanguageKey("painting", "author"))
                        .withStyle(net.minecraft.ChatFormatting.GRAY)));
    }

    public static java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.component.FireworkExplosion.Shape> fireworkShapes() {
        return FireworkShapes.BY_ITEM;
    }

    private static final class FireworkShapes {
        static final java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.component.FireworkExplosion.Shape> BY_ITEM = byItem();

        private static java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.component.FireworkExplosion.Shape> byItem() {
            final java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.component.FireworkExplosion.Shape> map = new java.util.LinkedHashMap<>();
            map.put(net.minecraft.world.item.Items.FIRE_CHARGE, net.minecraft.world.item.component.FireworkExplosion.Shape.LARGE_BALL);
            map.put(net.minecraft.world.item.Items.FEATHER, net.minecraft.world.item.component.FireworkExplosion.Shape.BURST);
            map.put(net.minecraft.world.item.Items.GOLD_NUGGET, net.minecraft.world.item.component.FireworkExplosion.Shape.STAR);
            for (final net.minecraft.world.item.Item head : List.of(net.minecraft.world.item.Items.SKELETON_SKULL,
                    net.minecraft.world.item.Items.WITHER_SKELETON_SKULL, net.minecraft.world.item.Items.CREEPER_HEAD,
                    net.minecraft.world.item.Items.PLAYER_HEAD, net.minecraft.world.item.Items.DRAGON_HEAD,
                    net.minecraft.world.item.Items.ZOMBIE_HEAD, net.minecraft.world.item.Items.PIGLIN_HEAD)) {
                map.put(head, net.minecraft.world.item.component.FireworkExplosion.Shape.CREEPER);
            }
            return java.util.Collections.unmodifiableMap(map);
        }
    }

    public static net.minecraft.world.item.DyeColor llamaSwag(final net.minecraft.world.entity.animal.equine.Llama llama) {
        final ItemStack body = llama.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY);
        return body.getItem() instanceof net.minecraft.world.item.BlockItem item
                && item.getBlock() instanceof net.minecraft.world.level.block.WoolCarpetBlock carpet ? carpet.getColor() : null;
    }

    public static List<Integer> inputSlotIndexes(final net.minecraft.world.inventory.ItemCombinerMenu menu) {
        final List<Integer> indexes = new java.util.ArrayList<>();
        for (int i = 0; i < menu.slots.size() && !(menu.slots.get(i).container instanceof net.minecraft.world.inventory.ResultContainer); i++) {
            indexes.add(i);
        }
        return indexes;
    }

    public static <T> net.minecraft.server.packs.metadata.MetadataSectionType<T> metadataSectionType(final String name,
            final com.mojang.serialization.Codec<T> codec) {
        return new net.minecraft.server.packs.metadata.MetadataSectionType<>(name, codec);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.core.RegistrySetBuilder addRegistry(final net.minecraft.core.RegistrySetBuilder builder, final ResourceKey key,
            final com.mojang.serialization.Lifecycle lifecycle, final net.minecraft.core.registries.SingleRegistryBootstrap bootstrap) {
        return builder.add(key, bootstrap);
    }

    public static net.minecraft.core.particles.SimpleParticleType newSimpleParticleType(final boolean alwaysShow) {
        return new net.minecraft.core.particles.SimpleParticleType(alwaysShow) {
        };
    }

    public static net.minecraft.world.item.context.UseOnContext newUseOnContext(final Level level, final Player player,
            final net.minecraft.world.InteractionHand hand, final ItemStack stack, final net.minecraft.world.phys.BlockHitResult hit) {
        return new net.minecraft.world.item.context.UseOnContext(level, player, hand, stack, hit) {
        };
    }

    public static net.minecraft.world.level.block.StairBlock newStairBlock(final net.minecraft.world.level.block.state.BlockState base,
            final net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        return new net.minecraft.world.level.block.StairBlock(base, properties) {
        };
    }

    public static float compostChance(final ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return -1.0F;
        }
        final net.minecraft.world.item.component.Compostable compostable = stack.get(net.minecraft.core.component.DataComponents.COMPOSTABLE);
        if (compostable != null) {
            return chanceOf(compostable.layers());
        }
        return LegacyCompostMap.INSTANCE.added(stack.getItem());
    }

    public static it.unimi.dsi.fastutil.objects.Object2FloatMap<net.minecraft.world.level.ItemLike> compostables() {
        return LegacyCompostMap.INSTANCE;
    }

    static float componentChance(final net.minecraft.world.level.ItemLike like) {
        try {
            final net.minecraft.world.item.component.Compostable compostable = like.asItem().components()
                    .get(net.minecraft.core.component.DataComponents.COMPOSTABLE);
            return compostable == null ? -1.0F : chanceOf(compostable.layers());
        } catch (final RuntimeException e) {
            return -1.0F;
        }
    }

    private static float chanceOf(final net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt layers) {
        if (layers instanceof net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt.Constant constant) {
            return constant.value() > 0 ? 1.0F : -1.0F;
        }
        if (layers instanceof net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt.Reference reference) {
            return switch (reference.key().identifier().getPath()) {
                case "compostable/low" -> 0.3F;
                case "compostable/low_medium" -> 0.5F;
                case "compostable/medium" -> 0.65F;
                case "compostable/medium_high" -> 0.85F;
                default -> 1.0F;
            };
        }
        return 1.0F;
    }

    static final class LegacyCompostMap extends it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap<net.minecraft.world.level.ItemLike> {
        static final LegacyCompostMap INSTANCE = new LegacyCompostMap();

        private LegacyCompostMap() {
            defaultReturnValue(-1.0F);
        }

        float added(final net.minecraft.world.item.Item item) {
            synchronized (this) {
                return super.containsKey(item) ? super.getFloat(item) : -1.0F;
            }
        }

        private float fallback(final Object key) {
            return key instanceof net.minecraft.world.level.ItemLike like ? componentChance(like) : -1.0F;
        }

        @Override
        public synchronized float put(final net.minecraft.world.level.ItemLike key, final float value) {
            return super.put(key, value);
        }

        @Override
        public synchronized float getFloat(final Object key) {
            if (super.containsKey(key)) {
                return super.getFloat(key);
            }
            final float chance = fallback(key);
            return chance < 0.0F ? defaultReturnValue() : chance;
        }

        @Override
        public synchronized float getOrDefault(final Object key, final float defaultValue) {
            if (super.containsKey(key)) {
                return super.getFloat(key);
            }
            final float chance = fallback(key);
            return chance < 0.0F ? defaultValue : chance;
        }

        @Override
        public synchronized boolean containsKey(final Object key) {
            return super.containsKey(key) || fallback(key) >= 0.0F;
        }
    }

    public static CompletableFuture<Void> reloadListener(final net.minecraft.server.packs.resources.PreparableReloadListener listener,
            final net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier barrier,
            final net.minecraft.server.packs.resources.ResourceManager manager, final net.minecraft.util.profiling.ProfilerFiller prepareProfiler,
            final net.minecraft.util.profiling.ProfilerFiller applyProfiler, final java.util.concurrent.Executor prepareExecutor,
            final java.util.concurrent.Executor applyExecutor) {
        if (listener instanceof LegacyReloadListener legacy) {
            return legacy.reload(barrier, manager, prepareProfiler, applyProfiler, prepareExecutor, applyExecutor);
        }
        final net.minecraft.server.packs.resources.PreparableReloadListener.SharedState state =
                new net.minecraft.server.packs.resources.PreparableReloadListener.SharedState(manager);
        listener.prepareSharedState(state);
        return listener.reload(state, prepareExecutor, barrier, applyExecutor);
    }

    public static net.minecraft.client.gui.components.CommandSuggestions.SuggestionsList newSuggestionsList(
            final net.minecraft.client.gui.components.CommandSuggestions owner, final int x, final int y, final int width,
            final List<com.mojang.brigadier.suggestion.Suggestion> suggestions, final boolean narrate) {
        return com.afterburner.loader.forge.LegacyFieldAccess.construct(SuggestionsListHolder.CONSTRUCTOR, owner, x, y, width, suggestions, narrate);
    }

    private static final class SuggestionsListHolder {
        static final java.lang.reflect.Constructor<net.minecraft.client.gui.components.CommandSuggestions.SuggestionsList> CONSTRUCTOR =
                com.afterburner.loader.forge.LegacyFieldAccess.constructor(net.minecraft.client.gui.components.CommandSuggestions.SuggestionsList.class,
                        net.minecraft.client.gui.components.CommandSuggestions.class, int.class, int.class, int.class, List.class, boolean.class);
    }

    private static final ClassValue<java.lang.reflect.Method> CONTENTS_TYPE = new ClassValue<>() {
        @Override
        protected java.lang.reflect.Method computeValue(final Class<?> type) {
            try {
                final java.lang.reflect.Method method = type.getMethod("type");
                method.setAccessible(true);
                return LegacyContentsType.class.isAssignableFrom(method.getReturnType()) ? method : null;
            } catch (final NoSuchMethodException | RuntimeException e) {
                return null;
            }
        }
    };

    public static com.mojang.serialization.MapCodec<? extends net.minecraft.network.chat.ComponentContents> contentsCodec(
            final net.minecraft.network.chat.ComponentContents contents) {
        final java.lang.reflect.Method method = CONTENTS_TYPE.get(contents.getClass());
        if (method != null) {
            try {
                if (method.invoke(contents) instanceof LegacyContentsType<?> type && type.codec() != null) {
                    return type.codec();
                }
            } catch (final ReflectiveOperationException e) {
            }
        }
        return com.mojang.serialization.MapCodec.unit(contents);
    }

    public static LegacyMobEffectTextureManager mobEffectTextures(final net.minecraft.client.Minecraft minecraft) {
        return LegacyMobEffectTextureManager.INSTANCE;
    }

    public static net.minecraft.resources.Identifier intentionalMissingTexture() {
        return net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
    }

    public static net.minecraft.world.level.block.entity.BlockEntityType<?> bedBlockEntityType() {
        return BedType.TYPE;
    }

    private static final class BedType {
        static final net.minecraft.world.level.block.entity.BlockEntityType<?> TYPE =
                com.afterburner.loader.forge.LegacyFieldAccess.allocate(net.minecraft.world.level.block.entity.BlockEntityType.class);
    }

    public static LegacyFeature<?> simpleBlockFeature() {
        return LegacySimpleBlockFeature.INSTANCE;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static net.minecraft.world.level.levelgen.feature.Feature configuredFeature(final LegacyFeature feature,
            final LegacyFeatureConfiguration config) {
        if (feature instanceof LegacySimpleBlockFeature && config instanceof LegacySimpleBlockConfiguration simple) {
            return LegacySimpleBlockFeature.configured(simple);
        }
        return new LegacyConfiguredFeature(feature, config);
    }

    @SuppressWarnings("rawtypes")
    public static net.minecraft.core.Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> placedInline(
            final LegacyFeature feature, final LegacyFeatureConfiguration config,
            final net.minecraft.world.level.levelgen.placement.PlacementModifier... modifiers) {
        return net.minecraft.data.worldgen.placement.PlacementUtils.inlinePlaced(configuredFeature(feature, config), modifiers);
    }

    @SuppressWarnings("rawtypes")
    public static net.minecraft.core.Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> placedFiltered(
            final LegacyFeature feature, final LegacyFeatureConfiguration config,
            final net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate predicate) {
        return placedInline(feature, config, net.minecraft.world.level.levelgen.placement.BlockPredicateFilter.forPredicate(predicate));
    }

    @SuppressWarnings("rawtypes")
    public static net.minecraft.core.Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> placedWhenEmpty(
            final LegacyFeature feature, final LegacyFeatureConfiguration config) {
        return placedFiltered(feature, config, net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate.ONLY_IN_AIR_PREDICATE);
    }

    public static com.mojang.serialization.Codec<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> spawnerDataCodec() {
        return SpawnerCodec.CODEC;
    }

    private static final class SpawnerCodec {
        static final com.mojang.serialization.Codec<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> CODEC =
                net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData.CODEC.codec();
    }

    public static boolean arrowInGround(final net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow) {
        final java.lang.invoke.MethodHandle handle = ArrowHandles.IN_GROUND;
        if (handle == null) {
            return false;
        }
        try {
            return (boolean) handle.invoke(arrow);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    public static void setArrowInGround(final net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow, final boolean inGround) {
        final java.lang.invoke.MethodHandle handle = ArrowHandles.SET_IN_GROUND;
        if (handle == null) {
            return;
        }
        try {
            handle.invoke(arrow, inGround);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private static final class ArrowHandles {
        static final java.lang.invoke.MethodHandle IN_GROUND = find("isInGround");
        static final java.lang.invoke.MethodHandle SET_IN_GROUND = find("setInGround", boolean.class);

        private static java.lang.invoke.MethodHandle find(final String name, final Class<?>... parameters) {
            try {
                return java.lang.invoke.MethodHandles.lookup().unreflect(com.afterburner.loader.forge.LegacyFieldAccess.method(
                        net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, name, parameters));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    public static String fpsString(final net.minecraft.client.Minecraft minecraft) {
        return minecraft.getFps() + " fps";
    }

    public static net.minecraft.world.item.component.CustomModelData customModelDataDefault() {
        return ModelDataDefault.DEFAULT;
    }

    private static final class ModelDataDefault {
        static final net.minecraft.world.item.component.CustomModelData DEFAULT = LegacyCallbackHooks.customModelData(0);
    }

    public static int customModelDataValue(final net.minecraft.world.item.component.CustomModelData data) {
        final Float value = data.getFloat(0);
        return value == null ? 0 : (int) value.floatValue();
    }

    public static com.mojang.serialization.Codec<net.minecraft.network.chat.Component> flatComponentCodec() {
        return FlatCodec.CODEC;
    }

    private static final class FlatCodec {
        static final com.mojang.serialization.Codec<net.minecraft.network.chat.Component> CODEC =
                net.minecraft.network.chat.ComponentSerialization.flatRestrictedCodec(Integer.MAX_VALUE);
    }

    public static net.minecraft.resources.Identifier defaultFont() {
        return DefaultFont.ID;
    }

    private static final class DefaultFont {
        static final net.minecraft.resources.Identifier ID = net.minecraft.resources.Identifier.withDefaultNamespace("default");
    }

    public static net.minecraft.world.item.crafting.Ingredient fireworkPaper() {
        return Fireworks.PAPER;
    }

    public static net.minecraft.world.item.crafting.Ingredient fireworkGunpowder() {
        return Fireworks.GUNPOWDER;
    }

    public static net.minecraft.world.item.crafting.Ingredient fireworkStar() {
        return Fireworks.STAR;
    }

    public static net.minecraft.world.item.crafting.Ingredient fireworkShape() {
        return Fireworks.SHAPE;
    }

    public static net.minecraft.world.item.crafting.Ingredient fireworkTrail() {
        return Fireworks.TRAIL;
    }

    public static net.minecraft.world.item.crafting.Ingredient fireworkTwinkle() {
        return Fireworks.TWINKLE;
    }

    private static final class Fireworks {
        static final net.minecraft.world.item.crafting.Ingredient PAPER =
                net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.PAPER);
        static final net.minecraft.world.item.crafting.Ingredient GUNPOWDER =
                net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.GUNPOWDER);
        static final net.minecraft.world.item.crafting.Ingredient STAR =
                net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.FIREWORK_STAR);
        static final net.minecraft.world.item.crafting.Ingredient TRAIL =
                net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.DIAMOND);
        static final net.minecraft.world.item.crafting.Ingredient TWINKLE =
                net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.GLOWSTONE_DUST);
        static final net.minecraft.world.item.crafting.Ingredient SHAPE;

        static {
            SHAPE = net.minecraft.world.item.crafting.Ingredient.of(
                    net.minecraft.world.item.Items.FIRE_CHARGE, net.minecraft.world.item.Items.FEATHER,
                    net.minecraft.world.item.Items.GOLD_NUGGET, net.minecraft.world.item.Items.SKELETON_SKULL,
                    net.minecraft.world.item.Items.WITHER_SKELETON_SKULL, net.minecraft.world.item.Items.CREEPER_HEAD,
                    net.minecraft.world.item.Items.PLAYER_HEAD, net.minecraft.world.item.Items.DRAGON_HEAD,
                    net.minecraft.world.item.Items.ZOMBIE_HEAD, net.minecraft.world.item.Items.PIGLIN_HEAD);
        }
    }

    public static int livingLerpSteps(final net.minecraft.world.entity.LivingEntity entity) {
        final net.minecraft.world.entity.InterpolationHandler handler = entity.getInterpolation();
        return handler != null && handler.hasActiveInterpolation() ? 3 : 0;
    }

    public static double livingLerpX(final net.minecraft.world.entity.LivingEntity entity) {
        final net.minecraft.world.entity.InterpolationHandler handler = entity.getInterpolation();
        return handler == null ? entity.getX() : handler.target().position().x;
    }

    public static double livingLerpY(final net.minecraft.world.entity.LivingEntity entity) {
        final net.minecraft.world.entity.InterpolationHandler handler = entity.getInterpolation();
        return handler == null ? entity.getY() : handler.target().position().y;
    }

    public static double livingLerpZ(final net.minecraft.world.entity.LivingEntity entity) {
        final net.minecraft.world.entity.InterpolationHandler handler = entity.getInterpolation();
        return handler == null ? entity.getZ() : handler.target().position().z;
    }

    public static double livingLerpYRot(final net.minecraft.world.entity.LivingEntity entity) {
        final net.minecraft.world.entity.InterpolationHandler handler = entity.getInterpolation();
        return handler == null ? entity.getYRot() : handler.target().yRot();
    }

    public static double livingLerpXRot(final net.minecraft.world.entity.LivingEntity entity) {
        final net.minecraft.world.entity.InterpolationHandler handler = entity.getInterpolation();
        return handler == null ? entity.getXRot() : handler.target().xRot();
    }

    public static boolean projectileLeftOwner(final net.minecraft.world.entity.projectile.Projectile projectile) {
        final java.lang.invoke.MethodHandle handle = ProjectileHandles.OUTSIDE_OWNER;
        if (handle == null) {
            return true;
        }
        try {
            return (boolean) handle.invoke(projectile);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private static final class ProjectileHandles {
        static final java.lang.invoke.MethodHandle OUTSIDE_OWNER = find();

        private static java.lang.invoke.MethodHandle find() {
            try {
                return java.lang.invoke.MethodHandles.lookup().unreflect(com.afterburner.loader.forge.LegacyFieldAccess.method(
                        net.minecraft.world.entity.projectile.Projectile.class, "isOutsideOwnerCollisionRange"));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    public static String chatFormattingName(final net.minecraft.ChatFormatting formatting) {
        return formatting.name().toLowerCase(java.util.Locale.ROOT);
    }

    public static net.minecraft.world.item.ItemStack advancementIcon(final net.minecraft.advancements.DisplayInfo display) {
        return display.icon().create();
    }

    public static java.util.concurrent.ExecutorService nonCriticalIoPool() {
        return net.minecraft.util.Util.nonCriticalIoPool().service();
    }

    public static com.google.common.collect.Multimap<String, String> collectedProblems(final net.minecraft.util.ProblemReporter.Collector collector) {
        final com.google.common.collect.ImmutableMultimap.Builder<String, String> problems = com.google.common.collect.ImmutableMultimap.builder();
        collector.forEach((path, problem) -> problems.put(path, problem.description()));
        return problems.build();
    }

    public static net.minecraft.nbt.ByteArrayTag byteArrayTag(final java.util.List<Byte> values) {
        final byte[] array = new byte[values.size()];
        for (int i = 0; i < array.length; i++) {
            final Byte value = values.get(i);
            array[i] = value == null ? 0 : value;
        }
        return new net.minecraft.nbt.ByteArrayTag(array);
    }

    public static net.minecraft.nbt.IntArrayTag intArrayTag(final java.util.List<Integer> values) {
        final int[] array = new int[values.size()];
        for (int i = 0; i < array.length; i++) {
            final Integer value = values.get(i);
            array[i] = value == null ? 0 : value;
        }
        return new net.minecraft.nbt.IntArrayTag(array);
    }

    public static net.minecraft.nbt.LongArrayTag longArrayTag(final java.util.List<Long> values) {
        final long[] array = new long[values.size()];
        for (int i = 0; i < array.length; i++) {
            final Long value = values.get(i);
            array[i] = value == null ? 0L : value;
        }
        return new net.minecraft.nbt.LongArrayTag(array);
    }

    public static net.minecraft.commands.CommandSourceStack withPermissionLevel(final net.minecraft.commands.CommandSourceStack source,
            final int level) {
        net.minecraft.server.permissions.PermissionLevel permission = net.minecraft.server.permissions.PermissionLevel.byId(level);
        if (permission == null) {
            permission = net.minecraft.server.permissions.PermissionLevel.ALL;
        }
        return source.withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.forLevel(permission));
    }

    public static net.minecraft.commands.arguments.coordinates.WorldCoordinates currentCoordinates() {
        return new net.minecraft.commands.arguments.coordinates.WorldCoordinates(
                new net.minecraft.commands.arguments.coordinates.WorldCoordinate(true, 0.0),
                new net.minecraft.commands.arguments.coordinates.WorldCoordinate(true, 0.0),
                new net.minecraft.commands.arguments.coordinates.WorldCoordinate(true, 0.0));
    }

    public static void keyPress(final net.minecraft.client.KeyboardHandler handler, final long window, final int key, final int scancode,
            final int action, final int modifiers) {
        handler.keyPress(window, action, new net.minecraft.client.input.KeyEvent(key, scancode, modifiers));
    }

    public static boolean recipeBookContains(final net.minecraft.stats.ServerRecipeBook book,
            final net.minecraft.world.item.crafting.RecipeHolder<?> recipe) {
        return recipe != null && book.contains(recipe.id());
    }

    public static java.util.Optional<net.minecraft.resources.Identifier> advancementBackground(
            final net.minecraft.advancements.DisplayInfo display) {
        return display.background().map(net.minecraft.core.ClientAsset.ResourceTexture::texturePath);
    }

    public static int videoModeRefreshRate(final com.mojang.blaze3d.platform.VideoMode mode) {
        return Math.round(mode.getRefreshRate());
    }

    public static com.mojang.serialization.MapCodec<net.minecraft.world.level.block.Block> blockCodec() {
        return BlockCodecs.BLOCK;
    }

    public static com.mojang.serialization.Codec<net.minecraft.world.level.block.state.BlockBehaviour.Properties> blockPropertiesCodec() {
        return BlockCodecs.PROPERTIES;
    }

    private static final class BlockCodecs {
        static final com.mojang.serialization.MapCodec<net.minecraft.world.level.block.Block> BLOCK =
                com.mojang.serialization.MapCodec.unit(() -> {
                    throw new UnsupportedOperationException("1.21 block codecs don't exist in 26.3");
                });
        static final com.mojang.serialization.Codec<net.minecraft.world.level.block.state.BlockBehaviour.Properties> PROPERTIES =
                com.mojang.serialization.MapCodec.unit(net.minecraft.world.level.block.state.BlockBehaviour.Properties::of).codec();
    }

    public static org.joml.Vector3f itemTransformRotation(final net.minecraft.client.resources.model.cuboid.ItemTransform transform) {
        return itemTransformVector(transform.rotation());
    }

    public static org.joml.Vector3f itemTransformTranslation(final net.minecraft.client.resources.model.cuboid.ItemTransform transform) {
        return itemTransformVector(transform.translation());
    }

    public static org.joml.Vector3f itemTransformScale(final net.minecraft.client.resources.model.cuboid.ItemTransform transform) {
        return itemTransformVector(transform.scale());
    }

    private static org.joml.Vector3f itemTransformVector(final org.joml.Vector3fc vector) {
        return vector instanceof org.joml.Vector3f mutable ? mutable : new org.joml.Vector3f(vector);
    }

    public static void setKeyDisplayName(final com.mojang.blaze3d.platform.InputConstants.Key key, final LegacyLazyLoadedValue<?> name) {
    }

    public static double addEntityXa(final net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet) {
        return packet.getMovement().x;
    }

    public static double addEntityYa(final net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet) {
        return packet.getMovement().y;
    }

    public static double addEntityZa(final net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet) {
        return packet.getMovement().z;
    }

    public static boolean connectionEncrypted(final net.minecraft.network.Connection connection) {
        final io.netty.channel.Channel channel = connection.channel();
        return channel != null && channel.pipeline().get("decrypt") != null;
    }

    public static byte listTagElementType(final net.minecraft.nbt.ListTag list) {
        return list.isEmpty() ? 0 : list.get(0).getId();
    }

    public static <T> net.minecraft.core.Holder.Direct<T> directHolder(final T value) {
        return new net.minecraft.core.Holder.Direct<>(value, net.minecraft.core.component.DataComponentMap.EMPTY);
    }

    public static net.minecraft.client.model.geom.PartPose partPose(final float x, final float y, final float z, final float xRot,
            final float yRot, final float zRot) {
        return net.minecraft.client.model.geom.PartPose.offsetAndRotation(x, y, z, xRot, yRot, zRot);
    }

    public static net.minecraft.client.resources.metadata.animation.AnimationFrame animationFrame(final int index, final int time) {
        return time == -1 ? new net.minecraft.client.resources.metadata.animation.AnimationFrame(index)
                : new net.minecraft.client.resources.metadata.animation.AnimationFrame(index, java.util.Optional.of(time));
    }

    public static net.minecraft.client.resources.metadata.gui.GuiSpriteScaling.NineSlice nineSlice(final int width, final int height,
            final net.minecraft.client.resources.metadata.gui.GuiSpriteScaling.NineSlice.Border border) {
        return new net.minecraft.client.resources.metadata.gui.GuiSpriteScaling.NineSlice(width, height, border, false);
    }

    public static int graphicsPresetId(final net.minecraft.client.GraphicsPreset preset) {
        return preset.ordinal();
    }

    public static net.minecraft.resources.Identifier styleFontId(final net.minecraft.network.chat.Style style) {
        return style.getFont() instanceof net.minecraft.network.chat.FontDescription.Resource resource ? resource.id()
                : net.minecraft.resources.Identifier.withDefaultNamespace("default");
    }

    public static net.minecraft.advancements.DisplayInfo displayInfo(final net.minecraft.world.item.ItemStack icon,
            final net.minecraft.network.chat.Component title, final net.minecraft.network.chat.Component description,
            final java.util.Optional<net.minecraft.resources.Identifier> background, final net.minecraft.advancements.AdvancementType type,
            final boolean showToast, final boolean announceChat, final boolean hidden) {
        return new net.minecraft.advancements.DisplayInfo(net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(icon), title,
                description, background.map(path -> new net.minecraft.core.ClientAsset.ResourceTexture(path, path)), type, showToast,
                announceChat, hidden);
    }

    public static net.minecraft.advancements.Advancement.Builder advancementDisplay(final net.minecraft.advancements.Advancement.Builder builder,
            final net.minecraft.world.item.ItemStack icon, final net.minecraft.network.chat.Component title,
            final net.minecraft.network.chat.Component description, final net.minecraft.resources.Identifier background,
            final net.minecraft.advancements.AdvancementType type, final boolean showToast, final boolean announceChat, final boolean hidden) {
        return builder.display(displayInfo(icon, title, description, java.util.Optional.ofNullable(background), type, showToast,
                announceChat, hidden));
    }

    public static net.minecraft.advancements.predicates.BlockPredicate.Builder blockPredicateOf(
            final net.minecraft.advancements.predicates.BlockPredicate.Builder builder, final net.minecraft.world.level.block.Block[] blocks) {
        return builder.of(net.minecraft.core.registries.BuiltInRegistries.BLOCK, blocks);
    }

    public static net.minecraft.advancements.triggers.Criterion<net.minecraft.advancements.triggers.ItemUsedOnLocationTrigger.TriggerInstance> placedBlock(
            final net.minecraft.world.level.block.Block block) {
        return net.minecraft.advancements.triggers.ItemUsedOnLocationTrigger.TriggerInstance.placedBlock(
                net.minecraft.core.registries.BuiltInRegistries.BLOCK, block);
    }

    public static <T> net.minecraft.core.HolderSet.Named<T> registryTag(final net.minecraft.core.Registry<T> registry,
            final net.minecraft.tags.TagKey<T> tag) {
        return registry.get(tag).orElseGet(() -> net.minecraft.core.HolderSet.emptyNamed(registry, tag));
    }

    public static java.util.concurrent.CompletableFuture<net.minecraft.world.entity.player.PlayerSkin> skinOrDefault(
            final net.minecraft.client.resources.SkinManager manager, final com.mojang.authlib.GameProfile profile) {
        return manager.get(profile).thenApply(skin -> skin.orElseGet(() -> net.minecraft.client.resources.DefaultPlayerSkin.get(profile)));
    }

    public static net.minecraft.world.phys.Vec3 vec3Of(final org.joml.Vector3f vector) {
        return new net.minecraft.world.phys.Vec3(vector);
    }

    public static net.minecraft.world.phys.Vec3 vec3FromRgb24(final int rgb) {
        return new net.minecraft.world.phys.Vec3((rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0);
    }

    public static net.minecraft.world.level.block.Block shulkerBoxByColor(final net.minecraft.world.item.DyeColor color) {
        if (color == null) {
            return net.minecraft.world.level.block.Blocks.SHULKER_BOX;
        }
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace(color.getSerializedName() + "_shulker_box"));
    }

    public static int defaultFoliageColor() {
        return net.minecraft.world.level.FoliageColor.FOLIAGE_DEFAULT;
    }

    public static net.minecraft.world.Difficulty levelSettingsDifficulty(final net.minecraft.world.level.LevelSettings settings) {
        return settings.difficultySettings().difficulty();
    }

    public static int mapColorAbgr(final net.minecraft.world.level.material.MapColor color,
            final net.minecraft.world.level.material.MapColor.Brightness brightness) {
        final int argb = color.calculateARGBColor(brightness);
        return argb & 0xFF00FF00 | (argb >> 16 & 0xFF) | (argb & 0xFF) << 16;
    }

    public static int remainingAngerTime(final net.minecraft.world.entity.NeutralMob mob) {
        final long end = mob.getPersistentAngerEndTime();
        if (end == net.minecraft.world.entity.NeutralMob.NO_ANGER_END_TIME) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, end - mob.level().getGameTime()));
    }

    public static boolean hasAnyStructureReferences(final net.minecraft.world.level.chunk.ChunkAccess chunk) {
        return !chunk.getAllReferences().isEmpty();
    }

    public static java.util.List<net.minecraft.world.item.ItemStack> chargedProjectileItems(
            final net.minecraft.world.item.component.ChargedProjectiles projectiles) {
        return projectiles.itemCopies().toList();
    }

    public static float creatureProbability(final net.minecraft.world.level.biome.MobSpawnSettings settings) {
        return net.minecraft.world.level.biome.MobSpawnSettings.DEFAULT_CREATURE_WORLD_GEN_SPAWN_PROBABILITY;
    }

    public static float heightAdjustedTemperature(final net.minecraft.world.level.biome.Biome biome, final net.minecraft.core.BlockPos pos) {
        try {
            return (float) BiomeHandles.HEIGHT_ADJUSTED_TEMPERATURE.invokeExact(biome, pos, 63);
        } catch (final Throwable failure) {
            throw new IllegalStateException("Biome.getHeightAdjustedTemperature failed", failure);
        }
    }

    private static final class BiomeHandles {
        static final java.lang.invoke.MethodHandle HEIGHT_ADJUSTED_TEMPERATURE;

        static {
            try {
                HEIGHT_ADJUSTED_TEMPERATURE = java.lang.invoke.MethodHandles.lookup().unreflect(com.afterburner.loader.forge.LegacyFieldAccess.method(
                        net.minecraft.world.level.biome.Biome.class, "getHeightAdjustedTemperature", net.minecraft.core.BlockPos.class, int.class));
            } catch (final IllegalAccessException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }
    }

    public static net.minecraft.world.entity.player.Player.BedSleepingProblem bedNotPossibleHere() {
        return BedProblems.NOT_POSSIBLE_HERE;
    }

    public static net.minecraft.world.entity.player.Player.BedSleepingProblem bedNotPossibleNow() {
        return BedProblems.NOT_POSSIBLE_NOW;
    }

    public static net.minecraft.world.entity.player.Player.BedSleepingProblem[] bedProblems() {
        return BedProblems.VALUES.clone();
    }

    public static int bedProblemOrdinal(final net.minecraft.world.entity.player.Player.BedSleepingProblem problem) {
        final net.minecraft.world.entity.player.Player.BedSleepingProblem[] values = BedProblems.VALUES;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == problem) {
                return i;
            }
        }
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(problem)) {
                return i;
            }
        }
        return problem.message() == null ? 0 : 1;
    }

    private static final class BedProblems {
        static final net.minecraft.world.entity.player.Player.BedSleepingProblem NOT_POSSIBLE_HERE =
                new net.minecraft.world.entity.player.Player.BedSleepingProblem(null);
        static final net.minecraft.world.entity.player.Player.BedSleepingProblem NOT_POSSIBLE_NOW =
                new net.minecraft.world.entity.player.Player.BedSleepingProblem(
                        net.minecraft.network.chat.Component.translatable("block.minecraft.bed.no_sleep"));
        static final net.minecraft.world.entity.player.Player.BedSleepingProblem[] VALUES = {NOT_POSSIBLE_HERE, NOT_POSSIBLE_NOW,
                net.minecraft.world.entity.player.Player.BedSleepingProblem.TOO_FAR_AWAY,
                net.minecraft.world.entity.player.Player.BedSleepingProblem.OBSTRUCTED,
                net.minecraft.world.entity.player.Player.BedSleepingProblem.OTHER_PROBLEM,
                net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_SAFE};
    }

    public static boolean preventingPlayerRest(final net.minecraft.world.entity.monster.Monster monster,
            final net.minecraft.world.entity.player.Player player) {
        return !(monster.level() instanceof net.minecraft.server.level.ServerLevel level) || monster.isPreventingPlayerRest(level, player);
    }

    public static Iterable<net.minecraft.world.item.ItemStack> armorAndBodyArmorSlots(final net.minecraft.world.entity.LivingEntity entity) {
        final java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>(5);
        items.add(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET));
        items.add(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS));
        items.add(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST));
        items.add(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
        if (entity instanceof net.minecraft.world.entity.Mob) {
            items.add(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY));
        }
        return items;
    }

    public static java.util.Map<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> fluidValues(
            final net.minecraft.world.level.material.FluidState state) {
        final java.util.Map<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> values = new java.util.LinkedHashMap<>();
        state.getValues().forEach(value -> values.put(value.property(), value.value()));
        return values;
    }

    public static java.util.stream.Stream<net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid>> fluidTags(
            final net.minecraft.world.level.material.FluidState state) {
        return state.typeHolder().tags();
    }

    public static boolean stackFramed(final net.minecraft.world.item.ItemStack stack) {
        return false;
    }

    public static net.minecraft.world.entity.decoration.ItemFrame stackFrame(final net.minecraft.world.item.ItemStack stack) {
        return null;
    }

    public static boolean trialSpawnerCanSpawn(final net.minecraft.world.level.block.entity.trialspawner.TrialSpawner spawner,
            final net.minecraft.world.level.Level level) {
        return level instanceof net.minecraft.server.level.ServerLevel server && spawner.canSpawnInLevel(server);
    }

    public static net.minecraft.world.level.block.state.BlockState growingPlantPlacement(
            final net.minecraft.world.level.block.GrowingPlantHeadBlock block, final net.minecraft.world.level.LevelAccessor level) {
        return block.getStateForPlacement(level.getRandom());
    }

    public static boolean itemEnchantable(final net.minecraft.world.item.Item item, final net.minecraft.world.item.ItemStack stack) {
        return stack.isEnchantable();
    }

    public static boolean commandBlockPerform(final net.minecraft.world.level.BaseCommandBlock block, final net.minecraft.world.level.Level level) {
        return level instanceof net.minecraft.server.level.ServerLevel server && block.performCommand(server);
    }

    public static net.minecraft.world.level.saveddata.maps.MapId freeMapId(final net.minecraft.world.level.Level level) {
        return level instanceof net.minecraft.server.level.ServerLevel server ? server.getFreeMapId() : new net.minecraft.world.level.saveddata.maps.MapId(0);
    }

    public static java.util.stream.Stream<net.minecraft.resources.ResourceKey<net.minecraft.world.level.dimension.LevelStem>> dimensionKeysInOrder(
            final java.util.stream.Stream<net.minecraft.resources.ResourceKey<net.minecraft.world.level.dimension.LevelStem>> keys) {
        return net.minecraft.world.level.levelgen.WorldDimensions.keysInOrder(keys.collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)));
    }

    public static void poiAdd(final net.minecraft.world.entity.ai.village.poi.PoiManager manager, final net.minecraft.core.BlockPos pos,
            final net.minecraft.core.Holder<net.minecraft.world.entity.ai.village.poi.PoiType> type) {
        manager.add(pos, type);
    }

    public static net.minecraft.core.BlockPos randomPosTowardDirection(final net.minecraft.world.entity.PathfinderMob mob, final int distance,
            final net.minecraft.util.RandomSource random, final net.minecraft.core.BlockPos direction) {
        return net.minecraft.world.entity.ai.util.RandomPos.generateRandomPosTowardDirection(mob, distance, random, direction);
    }

    public static net.minecraft.core.BlockPos randomDirectionWithinRadians(final net.minecraft.util.RandomSource random, final int horizontal,
            final int vertical, final int yOffset, final double x, final double z, final double maxAngle) {
        return net.minecraft.world.entity.ai.util.RandomPos.generateRandomDirectionWithinRadians(random, 0.0, horizontal, vertical, yOffset, x, z, maxAngle);
    }

    public static boolean mobRestricted(final net.minecraft.world.entity.PathfinderMob mob, final int distance) {
        return net.minecraft.world.entity.ai.util.GoalUtils.mobRestricted(mob, distance);
    }

    public static java.util.OptionalInt bookshelfHitSlot(final net.minecraft.world.level.block.ChiseledBookShelfBlock block,
            final net.minecraft.world.phys.BlockHitResult hit, final net.minecraft.world.level.block.state.BlockState state) {
        return block.getHitSlot(hit, state.getValue(net.minecraft.world.level.block.ChiseledBookShelfBlock.FACING));
    }

    public static int lightBlockInto(final net.minecraft.world.level.BlockGetter level, final net.minecraft.world.level.block.state.BlockState from,
            final net.minecraft.core.BlockPos fromPos, final net.minecraft.world.level.block.state.BlockState to, final net.minecraft.core.BlockPos toPos,
            final net.minecraft.core.Direction direction, final int fallback) {
        return net.minecraft.world.phys.shapes.Shapes.faceShapeOccludes(
                net.minecraft.world.level.lighting.LightEngine.getOcclusionShape(from, direction),
                net.minecraft.world.level.lighting.LightEngine.getOcclusionShape(to, direction.getOpposite())) ? 16 : fallback;
    }

    public static boolean profileResolved(final net.minecraft.world.item.component.ResolvableProfile profile) {
        return !profile.partialProfile().properties().isEmpty();
    }

    public static boolean interactionShouldSwing(final net.minecraft.world.InteractionResult result) {
        return result instanceof net.minecraft.world.InteractionResult.Success success && success.shouldSwing();
    }

    public static boolean interactionIndicatesItemUse(final net.minecraft.world.InteractionResult result) {
        return result instanceof net.minecraft.world.InteractionResult.Success success && success.itemContext().wasItemInteraction();
    }

    public static void containersDropOnDestroy(final net.minecraft.world.level.block.state.BlockState oldState,
            final net.minecraft.world.level.block.state.BlockState newState, final net.minecraft.world.level.Level level,
            final net.minecraft.core.BlockPos pos) {
        if (!oldState.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container container) {
                net.minecraft.world.Containers.dropContents(level, pos, container);
                level.updateNeighbourForOutputSignal(pos, oldState.getBlock());
            }
        }
    }

    public static int opEntryLevel(final net.minecraft.server.players.ServerOpListEntry entry) {
        return entry.permissions().level().id();
    }

    public static java.util.Optional<net.minecraft.world.entity.EntityType<?>> entityTypeByTag(final net.minecraft.nbt.CompoundTag tag) {
        return tag.getString("id").map(net.minecraft.resources.Identifier::tryParse)
                .flatMap(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE::getOptional);
    }

    public static net.minecraft.world.RandomSequences randomSequences(final long seed) {
        return new net.minecraft.world.RandomSequences();
    }

    public static float biomeTemperatureAt(final net.minecraft.world.level.biome.Biome biome, final net.minecraft.core.BlockPos pos) {
        try {
            return (float) BiomeTemperatureHandle.TEMPERATURE.invokeExact(biome, pos, 63);
        } catch (final Throwable failure) {
            throw new IllegalStateException("Biome.getTemperature failed", failure);
        }
    }

    private static final class BiomeTemperatureHandle {
        static final java.lang.invoke.MethodHandle TEMPERATURE;

        static {
            try {
                TEMPERATURE = java.lang.invoke.MethodHandles.lookup().unreflect(com.afterburner.loader.forge.LegacyFieldAccess.method(
                        net.minecraft.world.level.biome.Biome.class, "getTemperature", net.minecraft.core.BlockPos.class, int.class));
            } catch (final IllegalAccessException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }
    }

    public static net.minecraft.world.scores.Scoreboard serverPlayerScoreboard(final net.minecraft.server.level.ServerPlayer player) {
        return player.level().getScoreboard();
    }

    public static net.minecraft.client.gui.screens.worldselection.SelectWorldScreen worldListScreen(
            final net.minecraft.client.gui.screens.worldselection.WorldSelectionList list) {
        return list.getScreen() instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen screen ? screen : null;
    }

    public static void editBoxDeleteText(final net.minecraft.client.gui.components.EditBox box, final int count) {
        if (net.minecraft.client.Minecraft.getInstance().hasControlDown()) {
            box.deleteWords(count);
        } else {
            box.deleteChars(count);
        }
    }

    public static int countRenderedSections(final net.minecraft.client.renderer.LevelRenderer renderer) {
        int count = 0;
        for (final net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection section : renderer.visibleSections()) {
            if (section.getSectionMesh().hasRenderableLayers()) {
                count++;
            }
        }
        return count;
    }

    public static String minecraftVersionType(final net.minecraft.client.Minecraft minecraft) {
        return "release";
    }

    public static net.minecraft.client.OptionInstance<Boolean> optionsTouchscreen(final net.minecraft.client.Options options) {
        return TouchscreenOption.OPTION;
    }

    private static final class TouchscreenOption {
        static final net.minecraft.client.OptionInstance<Boolean> OPTION = net.minecraft.client.OptionInstance.createBoolean("options.touchscreen", false);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> remainingItemsFor(
            final net.minecraft.world.item.crafting.RecipeManager manager, final net.minecraft.world.item.crafting.RecipeType type,
            final net.minecraft.world.item.crafting.RecipeInput input, final net.minecraft.world.level.Level level) {
        final java.util.Optional<net.minecraft.world.item.crafting.RecipeHolder<?>> recipe = (java.util.Optional) manager.getRecipeFor(type, input, level);
        final net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> items =
                net.minecraft.core.NonNullList.withSize(input.size(), net.minecraft.world.item.ItemStack.EMPTY);
        if (recipe.isEmpty()) {
            for (int i = 0; i < items.size(); i++) {
                items.set(i, input.getItem(i));
            }
            return items;
        }
        if (recipe.get().value() instanceof net.minecraft.world.item.crafting.CraftingRecipe crafting
                && input instanceof net.minecraft.world.item.crafting.CraftingInput craftingInput) {
            return crafting.getRemainingItems(craftingInput);
        }
        for (int i = 0; i < items.size(); i++) {
            final net.minecraft.world.item.ItemStackTemplate remainder = input.getItem(i).getItem().getCraftingRemainder();
            if (remainder != null) {
                items.set(i, remainder.create());
            }
        }
        return items;
    }

    public static java.util.Map<net.minecraft.resources.Identifier, java.util.List<net.minecraft.server.packs.resources.Resource>> listResourceStacks(
            final net.minecraft.server.packs.resources.ResourceManager manager, final String path,
            final java.util.function.Predicate<net.minecraft.resources.Identifier> filter) {
        return manager.listResourceStacks(path, filter::test);
    }

    public static java.util.Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> noTooltipImage() {
        return java.util.Optional.empty();
    }

    public static net.minecraft.resources.Identifier noTooltipStyle() {
        return null;
    }

    public static int editBoxTextColor() {
        return 0xFFE0E0E0;
    }

    public static int editBoxCursorColor() {
        return 0xFFD0D0D0;
    }

    public static boolean editBoxFlagOn() {
        return true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.phys.Vec3 renderOffset(final net.minecraft.client.renderer.entity.EntityRenderer renderer,
            final net.minecraft.world.entity.Entity entity, final float partialTick) {
        return renderer.getRenderOffset(renderer.createRenderState(entity, partialTick));
    }

    public static net.minecraft.world.phys.Vec3 avatarRenderOffset(final net.minecraft.client.renderer.entity.player.AvatarRenderer<?> renderer,
            final net.minecraft.client.player.AbstractClientPlayer player, final float partialTick) {
        return renderOffset(renderer, player, partialTick);
    }

    public static net.minecraft.world.phys.Vec3 cloudColor(final net.minecraft.client.multiplayer.ClientLevel level, final float partialTick) {
        final org.joml.Vector4fc color = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().attributeProbe()
                .getValue(net.minecraft.world.attribute.EnvironmentAttributes.CLOUD_COLOR, partialTick);
        return new net.minecraft.world.phys.Vec3(color.x(), color.y(), color.z());
    }

    public static void visitGameRuleTypes(final net.minecraft.world.level.gamerules.GameRuleTypeVisitor visitor) {
        final java.lang.reflect.Method legacy = LegacyVisit.METHOD.get(visitor.getClass());
        final net.minecraft.world.level.gamerules.GameRules rules =
                new net.minecraft.world.level.gamerules.GameRules(net.minecraft.world.flag.FeatureFlags.REGISTRY.allFlags());
        if (legacy == null) {
            rules.visitGameRuleTypes(visitor);
            return;
        }
        rules.visitGameRuleTypes(new net.minecraft.world.level.gamerules.GameRuleTypeVisitor() {
            @Override
            public <T> void visit(final net.minecraft.world.level.gamerules.GameRule<T> rule) {
                final Object value = rule.defaultValue();
                final Object type = value instanceof Boolean bool ? LegacyGameRules.BooleanValue.create(bool)
                        : value instanceof Integer number ? LegacyGameRules.IntegerValue.create(number) : null;
                if (type == null) {
                    return;
                }
                try {
                    legacy.invoke(visitor, rule, type);
                } catch (final IllegalAccessException e) {
                    throw new IllegalStateException(e);
                } catch (final java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause() instanceof RuntimeException runtime ? runtime : new IllegalStateException(e.getCause());
                }
            }
        });
    }

    private static final class LegacyVisit {
        static final ClassValue<java.lang.reflect.Method> METHOD = new ClassValue<>() {
            @Override
            protected java.lang.reflect.Method computeValue(final Class<?> type) {
                for (Class<?> at = type; at != null && at != Object.class; at = at.getSuperclass()) {
                    try {
                        final java.lang.reflect.Method method = at.getDeclaredMethod("visit",
                                net.minecraft.world.level.gamerules.GameRule.class, LegacyGameRules.Type.class);
                        method.setAccessible(true);
                        return method;
                    } catch (final NoSuchMethodException | RuntimeException e) {
                    }
                }
                return null;
            }
        };
    }

    public static net.minecraft.server.packs.repository.Pack.Metadata readPackMetadataOfVersion(final net.minecraft.server.packs.PackLocationInfo location,
            final net.minecraft.server.packs.repository.Pack.ResourcesSupplier resources, final int version) {
        final net.minecraft.WorldVersion current = net.minecraft.SharedConstants.getCurrentVersion();
        final net.minecraft.server.packs.PackType type = current.packVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES).major() == version
                ? net.minecraft.server.packs.PackType.CLIENT_RESOURCES : net.minecraft.server.packs.PackType.SERVER_DATA;
        final net.minecraft.server.packs.metadata.pack.PackFormat format = current.packVersion(type).major() == version
                ? current.packVersion(type) : net.minecraft.server.packs.metadata.pack.PackFormat.of(version, 0);
        return net.minecraft.server.packs.repository.Pack.readPackMetadata(location, resources, format, type);
    }

    public static String targetName() {
        return "afterburner legacy target";
    }

    public static int targetSize(final int size) {
        return Math.max(1, size);
    }

    public static com.mojang.renderpearl.api.GpuFormat targetColorFormat() {
        return com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM;
    }

    public static com.mojang.renderpearl.api.GpuFormat targetDepthFormat(final boolean useDepth, final boolean clearError) {
        return useDepth ? com.mojang.renderpearl.api.GpuFormat.D32_FLOAT : null;
    }

    public static boolean targetUsesDepth(final com.mojang.renderpearl.api.GpuFormat depthFormat) {
        return depthFormat != null;
    }

    public static boolean targetClearError(final com.mojang.renderpearl.api.GpuFormat depthFormat) {
        return false;
    }

    public static net.minecraft.world.item.ItemStack itemStackWithComponents(final net.minecraft.world.level.ItemLike item, final int count,
            final net.minecraft.core.component.PatchedDataComponentMap components) {
        return new net.minecraft.world.item.ItemStack(item.asItem().builtInRegistryHolder(), count, components.asPatch());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.resources.Identifier entityTextureLocation(final net.minecraft.client.renderer.entity.EntityRenderer renderer,
            final net.minecraft.world.entity.Entity entity) {
        final java.lang.reflect.Method legacy = LegacyTextureLocation.METHOD.get(renderer.getClass());
        if (legacy != null) {
            try {
                return (net.minecraft.resources.Identifier) legacy.invoke(renderer, entity);
            } catch (final IllegalAccessException e) {
                throw new IllegalStateException(e);
            } catch (final java.lang.reflect.InvocationTargetException e) {
                throw e.getCause() instanceof RuntimeException runtime ? runtime : new IllegalStateException(e.getCause());
            }
        }
        if (renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer living
                && entity instanceof net.minecraft.world.entity.LivingEntity) {
            return living.getTextureLocation((net.minecraft.client.renderer.entity.state.LivingEntityRenderState) living.createRenderState(entity, 1.0F));
        }
        return net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
    }

    private static final class LegacyTextureLocation {
        static final ClassValue<java.lang.reflect.Method> METHOD = new ClassValue<>() {
            @Override
            protected java.lang.reflect.Method computeValue(final Class<?> type) {
                for (Class<?> at = type; at != null && at != Object.class; at = at.getSuperclass()) {
                    try {
                        final java.lang.reflect.Method method = at.getDeclaredMethod("getTextureLocation", net.minecraft.world.entity.Entity.class);
                        if (method.getReturnType() == net.minecraft.resources.Identifier.class) {
                            method.setAccessible(true);
                            return method;
                        }
                    } catch (final NoSuchMethodException | RuntimeException e) {
                    }
                }
                return null;
            }
        };
    }

    private static volatile Object[] paletteCache = new Object[2];

    public static net.minecraft.world.level.chunk.LevelChunkSection chunkSection(
            final net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes) {
        return new net.minecraft.world.level.chunk.LevelChunkSection(paletteFactory(biomes));
    }

    public static net.minecraft.world.level.chunk.PalettedContainerFactory paletteFactory(
            final net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes) {
        final Object[] cache = paletteCache;
        if (cache[0] == biomes) {
            return (net.minecraft.world.level.chunk.PalettedContainerFactory) cache[1];
        }
        final net.minecraft.world.level.chunk.PalettedContainerFactory factory = net.minecraft.world.level.chunk.PalettedContainerFactory.create(
                new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(java.util.List.of(biomes)));
        paletteCache = new Object[] {biomes, factory};
        return factory;
    }

    @SuppressWarnings("unchecked")
    public static net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> paletteBiomes(
            final net.minecraft.world.level.chunk.PalettedContainerFactory factory) {
        final Object[] cache = paletteCache;
        return cache[1] == factory ? (net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome>) cache[0] : null;
    }

    public static net.minecraft.nbt.ListTag inventorySave(final net.minecraft.world.entity.player.Inventory inventory,
            final net.minecraft.nbt.ListTag list) {
        final net.minecraft.world.level.storage.TagValueOutput out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                net.minecraft.util.ProblemReporter.DISCARDING, inventory.player.registryAccess());
        inventory.save(out.list("Inventory", net.minecraft.world.ItemStackWithSlot.CODEC));
        list.addAll(out.buildResult().getListOrEmpty("Inventory"));
        return list;
    }

    public static void inventoryLoad(final net.minecraft.world.entity.player.Inventory inventory, final net.minecraft.nbt.ListTag list) {
        final net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.put("Inventory", list);
        inventory.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,
                inventory.player.registryAccess(), tag).listOrEmpty("Inventory", net.minecraft.world.ItemStackWithSlot.CODEC));
    }

    public static net.minecraft.world.item.ItemStack recipeToastSymbol(final net.minecraft.world.item.crafting.Recipe<?> recipe) {
        final java.lang.reflect.Method own = LegacyToastSymbol.METHOD.get(recipe.getClass());
        if (own != null) {
            try {
                return (net.minecraft.world.item.ItemStack) own.invoke(recipe);
            } catch (final IllegalAccessException e) {
                throw new IllegalStateException(e);
            } catch (final java.lang.reflect.InvocationTargetException e) {
                throw e.getCause() instanceof RuntimeException runtime ? runtime : new IllegalStateException(e.getCause());
            }
        }
        final net.minecraft.world.item.crafting.RecipeType<?> type = recipe.getType();
        final net.minecraft.world.level.block.Block block;
        if (type == net.minecraft.world.item.crafting.RecipeType.SMELTING) {
            block = net.minecraft.world.level.block.Blocks.FURNACE;
        } else if (type == net.minecraft.world.item.crafting.RecipeType.BLASTING) {
            block = net.minecraft.world.level.block.Blocks.BLAST_FURNACE;
        } else if (type == net.minecraft.world.item.crafting.RecipeType.SMOKING) {
            block = net.minecraft.world.level.block.Blocks.SMOKER;
        } else if (type == net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING) {
            block = net.minecraft.world.level.block.Blocks.CAMPFIRE;
        } else if (type == net.minecraft.world.item.crafting.RecipeType.STONECUTTING) {
            block = net.minecraft.world.level.block.Blocks.STONECUTTER;
        } else if (type == net.minecraft.world.item.crafting.RecipeType.SMITHING) {
            block = net.minecraft.world.level.block.Blocks.SMITHING_TABLE;
        } else {
            block = net.minecraft.world.level.block.Blocks.CRAFTING_TABLE;
        }
        return new net.minecraft.world.item.ItemStack(block);
    }

    private static final class LegacyToastSymbol {
        static final ClassValue<java.lang.reflect.Method> METHOD = new ClassValue<>() {
            @Override
            protected java.lang.reflect.Method computeValue(final Class<?> type) {
                try {
                    final java.lang.reflect.Method method = type.getMethod("getToastSymbol");
                    if (method.getReturnType() == net.minecraft.world.item.ItemStack.class) {
                        method.setAccessible(true);
                        return method;
                    }
                } catch (final NoSuchMethodException | RuntimeException e) {
                }
                return null;
            }
        };
    }

    @SuppressWarnings("rawtypes")
    public static boolean superShouldShowName(final net.minecraft.client.renderer.entity.EntityRenderer self,
            final net.minecraft.world.entity.Entity entity) {
        return entity.shouldShowName()
                || entity.hasCustomName() && entity == net.minecraft.client.Minecraft.getInstance().crosshairPickEntity;
    }

    public static float sunAngle(final net.minecraft.world.level.Level level, final float partialTick) {
        final Float degrees = level.environmentAttributes().getDimensionValue(net.minecraft.world.attribute.EnvironmentAttributes.SUN_ANGLE);
        return degrees * ((float) Math.PI / 180.0F);
    }

    public static <T extends net.minecraft.world.entity.Entity> java.util.function.Consumer<T> defaultStackConfig(
            final net.minecraft.server.level.ServerLevel level, final net.minecraft.world.item.ItemStack stack,
            final net.minecraft.world.entity.player.Player player) {
        final net.minecraft.world.entity.PostSpawnProcessor<T> processor = net.minecraft.world.entity.EntityType.createDefaultStackConfig(level, stack, player);
        return processor::apply;
    }

    public static com.mojang.serialization.Codec<?> lootDataCodec(final net.minecraft.world.level.storage.loot.LootDataType<?> type) {
        if (type == net.minecraft.world.level.storage.loot.LootDataType.TABLE) {
            return net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC;
        }
        if (type == net.minecraft.world.level.storage.loot.LootDataType.PREDICATE) {
            return net.minecraft.world.level.storage.loot.predicates.LootItemCondition.DIRECT_CODEC;
        }
        if (type == net.minecraft.world.level.storage.loot.LootDataType.MODIFIER) {
            return net.minecraft.world.level.storage.loot.functions.LootItemFunctions.DIRECT_CODEC;
        }
        throw new UnsupportedOperationException("1.21 had no loot data type " + type);
    }

    public static net.minecraft.world.level.chunk.HashMapPalette<Object> hashMapPalette(final net.minecraft.core.IdMap<?> registry,
            final int bits, final net.minecraft.world.level.chunk.PaletteResize<?> resize) {
        return new net.minecraft.world.level.chunk.HashMapPalette<>(bits);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int paletteIdFor(final net.minecraft.world.level.chunk.Palette palette, final Object value) {
        return palette.idFor(value, net.minecraft.world.level.chunk.PaletteResize.noResizeExpected());
    }

    public static net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion thrownPotion(
            final net.minecraft.world.level.Level level, final double x, final double y, final double z) {
        return new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion(level, x, y, z,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SPLASH_POTION));
    }

    public static net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion thrownPotionBy(
            final net.minecraft.world.level.Level level, final net.minecraft.world.entity.LivingEntity shooter) {
        return new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion(level, shooter,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SPLASH_POTION));
    }

    public static net.minecraft.network.chat.MutableComponent updateForEntity(final net.minecraft.commands.CommandSourceStack source,
            final net.minecraft.network.chat.Component component, final net.minecraft.world.entity.Entity entity, final int depth)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (depth > 100) {
            return component.copy();
        }
        return net.minecraft.network.chat.ComponentUtils.resolve(net.minecraft.network.chat.ResolutionContext.builder()
                .withSource(source).withEntityOverride(entity).build(), component);
    }

    public static void superRemoveFromBlockToItemMap(final net.minecraft.world.item.BlockItem self,
            final java.util.Map<net.minecraft.world.level.block.Block, net.minecraft.world.item.Item> map,
            final net.minecraft.world.item.Item item) {
        map.remove(self.getBlock());
    }

    public static net.minecraft.core.particles.SimpleParticleType flashParticle() {
        return net.minecraft.core.particles.ParticleTypes.END_ROD;
    }

    public static boolean superAddHitEffects(final Object self, final net.minecraft.world.level.block.state.BlockState state,
            final net.minecraft.world.level.Level level, final net.minecraft.world.phys.HitResult hit,
            final net.minecraft.client.particle.ParticleEngine engine) {
        return false;
    }

    private static float cullPartialTick = 1F;

    @SuppressWarnings("rawtypes")
    public static boolean entityShouldRender(final net.minecraft.client.renderer.entity.EntityRenderer self,
            final net.minecraft.world.entity.Entity entity, final net.minecraft.client.renderer.culling.Frustum frustum,
            final double x, final double y, final double z, final float partialTick, final MethodHandle old) {
        final float previous = cullPartialTick;
        cullPartialTick = partialTick;
        try {
            return (boolean) old.invoke(self, entity, frustum, x, y, z);
        } catch (final LinkageError e) {
            return superShouldRender(self, entity, frustum, x, y, z);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        } finally {
            cullPartialTick = previous;
        }
    }

    @SuppressWarnings("rawtypes")
    public static boolean superShouldRender(final net.minecraft.client.renderer.entity.EntityRenderer self,
            final net.minecraft.world.entity.Entity entity, final net.minecraft.client.renderer.culling.Frustum frustum,
            final double x, final double y, final double z) {
        if (!entity.shouldRender(x, y, z)) {
            return false;
        }
        net.minecraft.world.phys.AABB box = entity.getInterpolatedBoundingBox(cullPartialTick).inflate(0.5);
        if (box.hasNaN() || box.getSize() == 0.0) {
            box = new net.minecraft.world.phys.AABB(entity.getX() - 2.0, entity.getY() - 2.0, entity.getZ() - 2.0,
                    entity.getX() + 2.0, entity.getY() + 2.0, entity.getZ() + 2.0);
        }
        return frustum.isVisible(box);
    }

    public static com.mojang.serialization.MapCodec<?> placementCodec(
            final net.minecraft.world.level.levelgen.structure.placement.StructurePlacement self, final MethodHandle old) {
        try {
            return ((LegacyStructurePlacementType<?>) old.invoke(self)).codec();
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static String prettyPrint(final net.minecraft.nbt.Tag tag) {
        return new net.minecraft.nbt.SnbtPrinterTagVisitor().visit(tag);
    }

    public static String prettyPrint(final net.minecraft.nbt.Tag tag, final boolean printBinaryBlobs) {
        return prettyPrint(tag);
    }

    public static StringBuilder prettyPrint(final StringBuilder builder, final net.minecraft.nbt.Tag tag, final int indentLevel,
            final boolean printBinaryBlobs) {
        return builder.append(new net.minecraft.nbt.SnbtPrinterTagVisitor("  ", Math.max(0, indentLevel),
                new java.util.ArrayList<>()).visit(tag));
    }

    public static void systemReportDetail(final net.minecraft.SystemReport report, final String name,
            final java.util.function.Supplier<String> value) {
        report.setDetail(name, (net.minecraft.CrashReportDetail<Object>) value::get);
    }

    private static final java.util.Map<Object, Object> SIGN_MATERIALS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Object, Object> HANGING_SIGN_MATERIALS = new java.util.concurrent.ConcurrentHashMap<>();

    public static java.util.Map<Object, Object> signMaterials() {
        return SIGN_MATERIALS;
    }

    public static java.util.Map<Object, Object> hangingSignMaterials() {
        return HANGING_SIGN_MATERIALS;
    }

    private static final ThreadLocal<net.minecraft.core.Vec3i> SUPER_VEC = new ThreadLocal<>();

    public static int superVecX(final net.minecraft.core.Vec3i vec) {
        SUPER_VEC.set(vec);
        return vec.getX();
    }

    public static int superVecY() {
        return SUPER_VEC.get().getY();
    }

    public static int superVecZ() {
        final net.minecraft.core.Vec3i vec = SUPER_VEC.get();
        SUPER_VEC.remove();
        return vec.getZ();
    }

    public static net.minecraft.core.Vec3i superVecBack(final int x) {
        return new net.minecraft.core.Vec3i(x, 0, 0);
    }

    public static net.minecraft.server.packs.repository.Pack.ResourcesSupplier packFromName(
            final java.util.function.Function<net.minecraft.server.packs.PackLocationInfo, net.minecraft.server.packs.PackResources> open) {
        return new net.minecraft.server.packs.repository.Pack.ResourcesSupplier() {
            @Override
            public net.minecraft.server.packs.PackMetadataResources openMetadata(final net.minecraft.server.packs.PackLocationInfo info) {
                return open.apply(info);
            }

            @Override
            public java.util.stream.Stream<net.minecraft.server.packs.PackResources> openResources(
                    final net.minecraft.server.packs.PackLocationInfo info,
                    final net.minecraft.server.packs.repository.Pack.Metadata metadata) {
                return java.util.stream.Stream.ofNullable(open.apply(info));
            }
        };
    }

    public static net.minecraft.world.item.SmithingTemplateItem armorTrimTemplate(final net.minecraft.resources.Identifier pattern,
            final net.minecraft.world.flag.FeatureFlag... flags) {
        return net.minecraft.world.item.SmithingTemplateItem.createArmorTrimTemplate(LegacyHooks.newItemProperties().requiredFeatures(flags));
    }

    public static net.minecraft.world.item.SmithingTemplateItem armorTrimTemplate(final net.minecraft.resources.ResourceKey<?> pattern,
            final net.minecraft.world.flag.FeatureFlag... flags) {
        return armorTrimTemplate(pattern.identifier(), flags);
    }

    public static LegacyEitherHolder<net.minecraft.world.item.JukeboxSong> jukeboxSong(final net.minecraft.world.item.JukeboxPlayable self) {
        return new LegacyEitherHolder<>(self.song());
    }

    public static void addToTooltip(final net.minecraft.world.item.component.TooltipProvider self,
            final net.minecraft.world.item.Item.TooltipContext context,
            final java.util.function.Consumer<net.minecraft.network.chat.Component> adder, final net.minecraft.world.item.TooltipFlag flag) {
        self.addToTooltip(context, adder, flag, net.minecraft.core.component.DataComponentMap.EMPTY);
    }

    public static net.minecraft.server.packs.PackResources packOpen(final net.minecraft.server.packs.repository.Pack self) {
        return self.open().findFirst().orElse(null);
    }

    public static net.minecraft.server.packs.PackResources openPrimary(final net.minecraft.server.packs.repository.Pack.ResourcesSupplier self,
            final net.minecraft.server.packs.PackLocationInfo info) {
        final net.minecraft.server.packs.PackMetadataResources metadata = self.openMetadata(info);
        if (metadata instanceof final net.minecraft.server.packs.PackResources resources) {
            return resources;
        }
        throw new UnsupportedOperationException("Pack " + info.id() + " has no primary resources in 26.3");
    }

    public static net.minecraft.server.packs.PackResources openFull(final net.minecraft.server.packs.repository.Pack.ResourcesSupplier self,
            final net.minecraft.server.packs.PackLocationInfo info, final net.minecraft.server.packs.repository.Pack.Metadata metadata) {
        return self.openResources(info, metadata).findFirst().orElse(null);
    }

    public static net.minecraft.world.item.Instrument instrument(final net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
            final int useDuration, final float range) {
        return new net.minecraft.world.item.Instrument(sound, useDuration / 20.0F, range, 0, net.minecraft.network.chat.Component.empty());
    }

    public static net.minecraft.world.item.equipment.trim.TrimMaterial trimMaterial(final String assetName,
            final net.minecraft.world.item.Item ingredient, final float itemModelIndex,
            final net.minecraft.network.chat.Component description, final java.util.Map<?, ?> overrides) {
        final int colon = assetName.indexOf(':');
        final Identifier palette = colon < 0 ? Identifier.withDefaultNamespace("trim/" + assetName)
                : Identifier.fromNamespaceAndPath(assetName.substring(0, colon), "trim/" + assetName.substring(colon + 1));
        return new net.minecraft.world.item.equipment.trim.TrimMaterial(palette, description);
    }

    public static net.minecraft.core.HolderGetter.Provider frozenGetterLookup(final net.minecraft.core.RegistryAccess.Frozen access) {
        return access;
    }

    public static java.util.function.BiFunction<ItemStack, net.minecraft.world.level.storage.loot.LootContext, ItemStack> composeLootFunctions(
            final List<? extends java.util.function.BiFunction<ItemStack, net.minecraft.world.level.storage.loot.LootContext, ItemStack>> functions) {
        final List<java.util.function.BiFunction<ItemStack, net.minecraft.world.level.storage.loot.LootContext, ItemStack>> list = List.copyOf(functions);
        if (list.isEmpty()) {
            return (stack, context) -> stack;
        }
        if (list.size() == 1) {
            return list.get(0);
        }
        return (stack, context) -> {
            ItemStack result = stack;
            for (final java.util.function.BiFunction<ItemStack, net.minecraft.world.level.storage.loot.LootContext, ItemStack> function : list) {
                result = function.apply(result, context);
            }
            return result;
        };
    }

    public static net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream> vanillaResource(
            final net.minecraft.server.packs.VanillaPackResources pack, final net.minecraft.server.packs.PackType type, final Identifier id) {
        return pack.fullResources().getResource(type, id);
    }

    public static net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream> vanillaRootResource(
            final net.minecraft.server.packs.VanillaPackResources pack, final String... path) {
        return pack.fullResources().getRootResource(path);
    }

    public static boolean attributeModifiersShown(final net.minecraft.world.item.component.ItemAttributeModifiers modifiers) {
        return true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.registries.codec.RegistryFileCodec<?> fileCodec3(final ResourceKey<? extends Registry<?>> key,
            final com.mojang.serialization.Codec<?> codec, final boolean allowInline) {
        return (net.minecraft.core.registries.codec.RegistryFileCodec<?>)
                net.minecraft.core.registries.codec.RegistryFileCodec.create((ResourceKey) key, (com.mojang.serialization.Codec) codec, allowInline);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional<net.minecraft.core.HolderOwner<?>> registryOwner(final net.minecraft.resources.RegistryOps<?> ops,
            final ResourceKey<? extends Registry<?>> key) {
        final Optional getter = ops.getter((ResourceKey) key);
        return getter;
    }

    public static java.util.function.Consumer<ItemStack> decorateLoot(
            final java.util.function.BiFunction<ItemStack, net.minecraft.world.level.storage.loot.LootContext, ItemStack> function,
            final java.util.function.Consumer<ItemStack> output, final net.minecraft.world.level.storage.loot.LootContext context) {
        return stack -> output.accept(function.apply(stack, context));
    }

    private static final java.util.Map<net.minecraft.world.entity.AnimationState, long[]> ANIMATION_TIMES =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static void animationUpdateTime(final net.minecraft.world.entity.AnimationState state, final float ageInTicks, final float speed) {
        if (!state.isStarted()) {
            return;
        }
        final long start = state.getTimeInMillis(0.0F);
        final long[] times = ANIMATION_TIMES.computeIfAbsent(state, s -> new long[] {start, Float.floatToIntBits(-start / 50.0F), 0L});
        synchronized (times) {
            if (times[0] != start) {
                times[0] = start;
                times[1] = Float.floatToIntBits(-start / 50.0F);
                times[2] = 0L;
            }
            times[2] += (long) ((ageInTicks - Float.intBitsToFloat((int) times[1])) * speed * 50.0F);
            times[1] = Float.floatToIntBits(ageInTicks);
        }
    }

    public static long animationAccumulatedTime(final net.minecraft.world.entity.AnimationState state) {
        final long[] times = ANIMATION_TIMES.get(state);
        if (times == null || !state.isStarted()) {
            return 0L;
        }
        synchronized (times) {
            return times[0] == state.getTimeInMillis(0.0F) ? times[2] : 0L;
        }
    }

    private static final String LEGACY_GAME_VERSION = "1.21.1";

    public static String worldVersionName(final net.minecraft.WorldVersion version) {
        return isRunningVersion(version) ? LEGACY_GAME_VERSION : version.name();
    }

    public static String worldVersionId(final net.minecraft.WorldVersion version) {
        return isRunningVersion(version) ? LEGACY_GAME_VERSION : version.id();
    }

    private static boolean isRunningVersion(final net.minecraft.WorldVersion version) {
        try {
            final net.minecraft.WorldVersion running = net.minecraft.SharedConstants.getCurrentVersion();
            return version == running || version.id().equals(running.id());
        } catch (final RuntimeException e) {
            return false;
        }
    }
}
