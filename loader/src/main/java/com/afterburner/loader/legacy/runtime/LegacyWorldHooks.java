package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.GameProfileRepository;
import com.mojang.datafixers.types.Type;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapDecoder;
import com.mojang.serialization.MapEncoder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntityGetter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.AmbientAdditionsSettings;
import net.minecraft.world.attribute.AmbientMoodSettings;
import net.minecraft.world.attribute.BackgroundMusic;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3fc;

public final class LegacyWorldHooks {
    private static final MethodHandle SET_FLAMMABLE = findFireSetter();
    private static final MethodHandle GET_EXHAUSTION = findFoodAccessor("exhaustionLevel", true);
    private static final MethodHandle SET_EXHAUSTION = findFoodAccessor("exhaustionLevel", false);

    private LegacyWorldHooks() {
    }

    public static void neighborChanged(final Level self, final BlockState state, final BlockPos pos, final Block block,
            final BlockPos fromPos, final boolean movedByPiston) {
        self.neighborChanged(state, pos, block, LegacyCallbackHooks.orientation(pos, fromPos), movedByPiston);
    }

    public static void updateNeighborsAtExceptFromFacing(final Level self, final BlockPos pos, final Block block,
            final Direction facing) {
        self.updateNeighborsAtExceptFromFacing(pos, block, facing, null);
    }

    public static LivingEntity getNearestEntity(final Level self, final Class<? extends LivingEntity> type,
            final TargetingConditions conditions, final LivingEntity target, final double x, final double y,
            final double z, final AABB box) {
        if (self instanceof final ServerEntityGetter getter) {
            return getter.getNearestEntity(type, conditions, target, x, y, z, box);
        }
        return null;
    }

    public static LivingEntity getNearestEntity(final LevelAccessor self, final Class<? extends LivingEntity> type,
            final TargetingConditions conditions, final LivingEntity target, final double x, final double y,
            final double z, final AABB box) {
        return getNearestEntity(self instanceof final Level level ? level : null, type, conditions, target, x, y, z, box);
    }

    public static LivingEntity getNearestEntityList(final Level self, final List<? extends LivingEntity> entities,
            final TargetingConditions conditions, final LivingEntity target, final double x, final double y,
            final double z) {
        if (self instanceof final ServerEntityGetter getter) {
            return getter.getNearestEntity(entities, conditions, target, x, y, z);
        }
        return null;
    }

    public static LivingEntity getNearestEntityList(final LevelAccessor self,
            final List<? extends LivingEntity> entities, final TargetingConditions conditions,
            final LivingEntity target, final double x, final double y, final double z) {
        return getNearestEntityList(self instanceof final Level level ? level : null, entities, conditions, target, x, y, z);
    }

    public static Player getNearestPlayer(final Level self, final TargetingConditions conditions,
            final LivingEntity target) {
        if (self instanceof final ServerEntityGetter getter) {
            return getter.getNearestPlayer(conditions, target);
        }
        return null;
    }

    public static Player getNearestPlayer(final LevelAccessor self, final TargetingConditions conditions,
            final LivingEntity target) {
        return getNearestPlayer(self instanceof final Level level ? level : null, conditions, target);
    }

    public static Player getNearestPlayerAt(final Level self, final TargetingConditions conditions,
            final LivingEntity target, final double x, final double y, final double z) {
        if (self instanceof final ServerEntityGetter getter) {
            return getter.getNearestPlayer(conditions, target, x, y, z);
        }
        return null;
    }

    public static Player getNearestPlayerAt(final LevelAccessor self, final TargetingConditions conditions,
            final LivingEntity target, final double x, final double y, final double z) {
        return getNearestPlayerAt(self instanceof final Level level ? level : null, conditions, target, x, y, z);
    }

    public static Player getNearestPlayerAt(final Level self, final TargetingConditions conditions, final double x,
            final double y, final double z) {
        if (self instanceof final ServerEntityGetter getter) {
            return getter.getNearestPlayer(conditions, x, y, z);
        }
        return null;
    }

    public static Player getNearestPlayerAt(final LevelAccessor self, final TargetingConditions conditions,
            final double x, final double y, final double z) {
        return getNearestPlayerAt(self instanceof final Level level ? level : null, conditions, x, y, z);
    }

    public static void neighborShapeChanged(final Level self, final Direction direction, final BlockState state,
            final BlockPos pos, final BlockPos fromPos, final int flags, final int recursion) {
        self.neighborShapeChanged(direction, pos, fromPos, state, flags, recursion);
    }

    public static void neighborShapeChanged(final LevelAccessor self, final Direction direction, final BlockState state,
            final BlockPos pos, final BlockPos fromPos, final int flags, final int recursion) {
        self.neighborShapeChanged(direction, pos, fromPos, state, flags, recursion);
    }

    public static int maxLightLevel(final BlockGetter self) {
        return 15;
    }

    public static DifficultyInstance currentDifficultyAt(final LevelAccessor self, final BlockPos pos) {
        if (self instanceof final Level level) {
            return LegacyGameHooks.currentDifficultyAt(level, pos);
        }
        return new DifficultyInstance(Difficulty.NORMAL, 0L, 0L, 0.0F);
    }

    public static float timeOfDay(final LevelAccessor self, final float partialTick) {
        if (self instanceof final Level level) {
            return (float) Mth.frac((double) level.getDefaultClockTime() / 24000.0 - 0.25);
        }
        return (float) Mth.frac((double) self.getGameTime() / 24000.0 - 0.25);
    }

    public static float serverShade(final ServerLevel self, final Direction direction, final boolean shaded) {
        return 1.0F;
    }

    public static BlockBehaviour.Properties dropsLike(final BlockBehaviour.Properties self, final Block block) {
        self.overrideLootTable(block.getLootTable());
        return self;
    }

    public static ItemStack stateCloneItemStack(final BlockState self, final net.minecraft.world.phys.HitResult hit,
            final LevelReader level, final BlockPos pos, final Player player) {
        return self.getCloneItemStack(level, pos, false);
    }

    public static boolean stateOnDestroyedByPlayer(final BlockState self, final Level level, final BlockPos pos,
            final Player player, final boolean willDestroy, final FluidState fluid) {
        return self.onDestroyedByPlayer(level, pos, player, willDestroy, fluid);
    }

    public static void stateOnBlockExploded(final BlockState self, final Level level, final BlockPos pos,
            final net.minecraft.world.level.Explosion explosion) {
        if (level instanceof final ServerLevel server) {
            self.onBlockExploded(server, pos, explosion);
        }
    }

    public static void stateOnCaughtFire(final BlockState self, final Level level, final BlockPos pos,
            final Direction direction, final LivingEntity entity) {
        self.onCaughtFire(level, pos, direction, entity);
    }

    public static boolean propagatesSkylightDown(final BlockState self, final BlockGetter level, final BlockPos pos) {
        return self.propagatesSkylightDown();
    }

    public static void setFlammable(final FireBlock self, final Block block, final int igniteOdds, final int burnOdds) {
        final MethodHandle setter = SET_FLAMMABLE;
        if (setter == null) {
            return;
        }
        try {
            setter.invoke(self, block, igniteOdds, burnOdds);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static MethodHandle findFireSetter() {
        try {
            return MethodHandles.privateLookupIn(FireBlock.class, MethodHandles.lookup()).findVirtual(FireBlock.class,
                    "setFlammable", MethodType.methodType(void.class, Block.class, int.class, int.class));
        } catch (final ReflectiveOperationException e) {
            return null;
        }
    }

    public static BiomeSpecialEffects.Builder fogColor(final BiomeSpecialEffects.Builder self, final int color) {
        LegacyBiomeEffects.setFog(self, color);
        return self;
    }

    public static BiomeSpecialEffects.Builder skyColor(final BiomeSpecialEffects.Builder self, final int color) {
        LegacyBiomeEffects.setSky(self, color);
        return self;
    }

    public static BiomeSpecialEffects.Builder waterFogColor(final BiomeSpecialEffects.Builder self, final int color) {
        LegacyBiomeEffects.setWaterFog(self, color);
        return self;
    }

    public static BiomeSpecialEffects.Builder ambientMoodSound(final BiomeSpecialEffects.Builder self,
            final AmbientMoodSettings settings) {
        LegacyBiomeEffects.setMoodSound(self, settings);
        return self;
    }

    public static BiomeSpecialEffects.Builder backgroundMusic(final BiomeSpecialEffects.Builder self,
            final Music music) {
        LegacyBiomeEffects.setMusic(self, music);
        return self;
    }

    public static BiomeSpecialEffects.Builder ambientLoopSound(final BiomeSpecialEffects.Builder self,
            final Holder<SoundEvent> sound) {
        LegacyBiomeEffects.setLoopSound(self, sound);
        return self;
    }

    public static BiomeSpecialEffects.Builder ambientAdditionsSound(final BiomeSpecialEffects.Builder self,
            final AmbientAdditionsSettings settings) {
        LegacyBiomeEffects.setAdditionsSound(self, settings);
        return self;
    }

    public static int biomeFogColor(final Biome self) {
        return color(attribute(self, EnvironmentAttributes.FOG_COLOR));
    }

    public static int biomeSkyColor(final Biome self) {
        return color(attribute(self, EnvironmentAttributes.SKY_COLOR));
    }

    public static int biomeWaterFogColor(final Biome self) {
        return color(attribute(self, EnvironmentAttributes.WATER_FOG_COLOR));
    }

    public static Optional<Music> biomeBackgroundMusic(final Biome self) {
        final BackgroundMusic music = attribute(self, EnvironmentAttributes.BACKGROUND_MUSIC);
        return music == null ? Optional.empty() : music.defaultMusic();
    }

    public static MobSpawnSettings mobSettings(final Biome self) {
        return attribute(self, EnvironmentAttributes.NATURAL_MOB_SPAWNS);
    }

    public static boolean coldEnoughToSnow(final Biome self, final BlockPos pos) {
        return self.coldEnoughToSnow(pos, 63);
    }

    private static <V> V attribute(final Biome self, final EnvironmentAttribute<V> attribute) {
        final EnvironmentAttributeMap.Entry<V, ?> entry = self.getAttributes().get(attribute);
        final V fallback = attribute.defaultValue();
        return entry == null ? fallback : entry.applyModifier(fallback);
    }

    private static int color(final Vector3fc color) {
        final int red = (int) Math.floor(color.x() * 255.0F);
        final int green = (int) Math.floor(color.y() * 255.0F);
        final int blue = (int) Math.floor(color.z() * 255.0F);
        return (red << 16) | (green << 8) | blue;
    }

    public static MobSpawnSettings.Builder addSpawn(final MobSpawnSettings.Builder self, final MobCategory category,
            final MobSpawnSettings.SpawnerData data) {
        return self.addSpawn(data.type(), category, LegacySpawnWeights.weight(data), data.count());
    }

    public static BlockPos levelSpawnPos(final LevelData self) {
        return self.getRespawnData().pos();
    }

    public static BlockPos levelSpawnPos(final ServerLevelData self) {
        return self.getRespawnData().pos();
    }

    public static float levelSpawnAngle(final ServerLevelData self) {
        return self.getRespawnData().yaw();
    }

    public static LevelData.RespawnData defaultRespawnData(final LevelData self) {
        return LevelData.RespawnData.DEFAULT;
    }

    public static boolean isLevelEnabled(final MinecraftServer self, final Level level) {
        return true;
    }

    public static void tell(final net.minecraft.util.thread.BlockableEventLoop<?> self, final Runnable task) {
        self.execute(task);
    }

    public static GameProfileRepository getProfileRepository(final MinecraftServer self) {
        return self.services().profileRepository();
    }

    public static <T extends net.minecraft.core.particles.ParticleOptions> boolean sendParticles(
            final ServerLevel self, final ServerPlayer player, final T options, final boolean overrideLimiter,
            final double x, final double y, final double z, final int count, final double xDist, final double yDist,
            final double zDist, final double speed) {
        return self.sendParticles(player, options, overrideLimiter, false, x, y, z, count, xDist, yDist, zDist, speed);
    }

    public static InteractionResult serverInteractOn(final ServerPlayer self, final Entity entity,
            final InteractionHand hand) {
        return self.interactOn(entity, hand, Vec3.ZERO);
    }

    public static ResourceKey<Level> getRespawnDimension(final ServerPlayer self) {
        final ServerPlayer.RespawnConfig config = self.getRespawnConfig();
        return config != null ? config.respawnData().dimension() : Level.OVERWORLD;
    }

    public static boolean isOp(final PlayerList self, final GameProfile profile) {
        return self.isOp(new NameAndId(profile));
    }

    public static net.minecraft.commands.CommandSourceStack commandSourceStack(
            final net.minecraft.commands.CommandSource source, final Vec3 position, final Vec2 rotation,
            final ServerLevel level, final int permissionLevel, final String textName, final Component displayName,
            final MinecraftServer server, final Entity entity) {
        PermissionLevel permission = PermissionLevel.byId(permissionLevel);
        if (permission == null) {
            permission = PermissionLevel.ALL;
        }
        final LevelBasedPermissionSet permissions = LevelBasedPermissionSet.forLevel(permission);
        if (entity != null) {
            return new net.minecraft.commands.CommandSourceStack(source, position, rotation, level, permissions, server,
                    entity);
        }
        return new net.minecraft.commands.CommandSourceStack(source, position, rotation, level, permissions, displayName,
                server);
    }

    public static boolean natural(final DimensionType self) {
        return !self.hasFixedTime();
    }

    public static String descriptionId(final Item self) {
        return self.getDescriptionId();
    }

    public static void verifyComponents(final Item self, final ItemStack stack) {
    }

    public static SoundEvent drinkingSound(final Item self) {
        return SoundEvents.GENERIC_DRINK.value();
    }

    public static void removeCooldown(final ItemCooldowns self, final Item item) {
        self.removeCooldown(BuiltInRegistries.ITEM.getKey(item));
    }

    public static ItemAttributeModifiers itemAttributeModifiers(final List<ItemAttributeModifiers.Entry> modifiers,
            final boolean showInTooltip) {
        return new ItemAttributeModifiers(modifiers);
    }

    public static <T> DataResult<T> customDataRead(final CustomData self, final MapDecoder<T> decoder) {
        return decoder.compressedDecode(NbtOps.INSTANCE, self.copyTag());
    }

    public static <T> DataResult<CustomData> customDataUpdate(final CustomData self, final DynamicOps<Tag> ops,
            final MapEncoder<T> encoder, final T value) {
        return encoder.encode(value, ops, ops.mapBuilder()).build(self.copyTag()).map(tag -> CustomData.of((CompoundTag) tag));
    }

    public static GameProfile gameProfile(final ResolvableProfile self) {
        return self.partialProfile();
    }

    public static void setExhaustion(final FoodData self, final float exhaustion) {
        invokeFood(SET_EXHAUSTION, self, exhaustion);
    }

    public static float getExhaustionLevel(final FoodData self) {
        final Object value = invokeFood(GET_EXHAUSTION, self, null);
        return value instanceof final Float exhaustion ? exhaustion : 0.0F;
    }

    private static MethodHandle findFoodAccessor(final String name, final boolean getter) {
        try {
            final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(FoodData.class, MethodHandles.lookup());
            return getter ? lookup.findGetter(FoodData.class, name, float.class)
                    : lookup.findSetter(FoodData.class, name, float.class);
        } catch (final ReflectiveOperationException e) {
            return null;
        }
    }

    private static Object invokeFood(final MethodHandle handle, final FoodData self, final Float value) {
        if (handle == null) {
            return null;
        }
        try {
            if (value == null) {
                return (Object) handle.invoke(self);
            }
            handle.invoke(self, value);
            return null;
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static BlastingRecipe blastingRecipe(final String group, final CookingBookCategory category,
            final Ingredient ingredient, final ItemStack result, final float experience, final int cookingTime) {
        return new BlastingRecipe(new Recipe.CommonInfo(true),
                new AbstractCookingRecipe.CookingBookInfo(category, group), ingredient,
                ItemStackTemplate.fromNonEmptyStack(result), experience, cookingTime);
    }

    public static SmokingRecipe smokingRecipe(final String group, final CookingBookCategory category,
            final Ingredient ingredient, final ItemStack result, final float experience, final int cookingTime) {
        return new SmokingRecipe(new Recipe.CommonInfo(true),
                new AbstractCookingRecipe.CookingBookInfo(category, group), ingredient,
                ItemStackTemplate.fromNonEmptyStack(result), experience, cookingTime);
    }

    public static SmithingTransformRecipe smithingTransformRecipe(final Ingredient template, final Ingredient base,
            final Ingredient addition, final ItemStack result) {
        return new SmithingTransformRecipe(new Recipe.CommonInfo(true), Optional.of(template), base,
                Optional.of(addition), ItemStackTemplate.fromNonEmptyStack(result));
    }

    private static RecipeSerializer<?> serializer(final String name) {
        return BuiltInRegistries.RECIPE_SERIALIZER.getValue(Identifier.withDefaultNamespace(name));
    }

    public static RecipeSerializer<?> shapedRecipeSerializer() {
        return serializer("crafting_shaped");
    }

    public static RecipeSerializer<?> shapelessRecipeSerializer() {
        return serializer("crafting_shapeless");
    }

    public static RecipeSerializer<?> smeltingRecipeSerializer() {
        return serializer("smelting");
    }

    public static RecipeSerializer<?> blastingRecipeSerializer() {
        return serializer("blasting");
    }

    public static RecipeSerializer<?> smokingRecipeSerializer() {
        return serializer("smoking");
    }

    public static RecipeSerializer<?> campfireRecipeSerializer() {
        return serializer("campfire_cooking");
    }

    public static NonNullList<Ingredient> patternIngredients(final ShapedRecipePattern self) {
        final NonNullList<Ingredient> ingredients = NonNullList.create();
        for (final Optional<Ingredient> ingredient : self.ingredients()) {
            ingredients.add(ingredient.orElse(LegacyGameHooks.emptyIngredient()));
        }
        return ingredients;
    }

    public static LegacyIngredientValue[] ingredientValues(final Ingredient self) {
        final net.minecraft.core.HolderSet<Item> set = IngredientValues.of(self);
        if (set == null) {
            return self.items().map(holder -> new LegacyIngredientValue.ItemValue(new ItemStack(holder.value())))
                    .toArray(LegacyIngredientValue[]::new);
        }
        final Optional<net.minecraft.tags.TagKey<Item>> key = set.unwrapKey();
        if (key.isPresent()) {
            return new LegacyIngredientValue[] {new LegacyIngredientValue.TagValue(key.get())};
        }
        final List<LegacyIngredientValue> values = new ArrayList<>();
        for (final Holder<Item> holder : set) {
            values.add(new LegacyIngredientValue.ItemValue(new ItemStack(holder.value())));
        }
        return values.toArray(new LegacyIngredientValue[0]);
    }

    private static final class IngredientValues {
        private static final MethodHandle GETTER = find();

        private static MethodHandle find() {
            try {
                return MethodHandles.privateLookupIn(Ingredient.class, MethodHandles.lookup())
                        .findGetter(Ingredient.class, "values", net.minecraft.core.HolderSet.class);
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }

        @SuppressWarnings("unchecked")
        static net.minecraft.core.HolderSet<Item> of(final Ingredient ingredient) {
            if (GETTER == null) {
                return null;
            }
            try {
                return (net.minecraft.core.HolderSet<Item>) GETTER.invoke(ingredient);
            } catch (final Throwable e) {
                return null;
            }
        }
    }

    public static Ingredient smithingTemplate(final SmithingTransformRecipe self) {
        return self.templateIngredient().orElse(LegacyGameHooks.emptyIngredient());
    }

    public static Ingredient smithingBase(final SmithingTransformRecipe self) {
        return self.baseIngredient();
    }

    public static Ingredient smithingAddition(final SmithingTransformRecipe self) {
        return self.additionIngredient().orElse(LegacyGameHooks.emptyIngredient());
    }

    public static Ingredient trimTemplate(final SmithingTrimRecipe self) {
        return self.templateIngredient().orElse(LegacyGameHooks.emptyIngredient());
    }

    public static Ingredient trimBase(final SmithingTrimRecipe self) {
        return self.baseIngredient();
    }

    public static Ingredient trimAddition(final SmithingTrimRecipe self) {
        return self.additionIngredient().orElse(LegacyGameHooks.emptyIngredient());
    }

    public static PotionContents potionContents(final Optional<Holder<Potion>> potion,
            final Optional<Integer> customColor, final List<net.minecraft.world.effect.MobEffectInstance> effects) {
        return new PotionContents(potion, customColor, effects, Optional.empty());
    }

    public static PotionBrewing emptyPotionBrewing() {
        return PotionBrewing.EMPTY;
    }

    public static ResourceKey<LootTable> emptyLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("empty"));
    }

    public static <T extends LegacyWeightedEntry> Optional<T> getRandomItem(final RandomSource random,
            final List<T> entries) {
        return LegacyWeightedRandomList.create(entries).getRandom(random);
    }

    public static int getTotalWeight(final List<? extends LegacyWeightedEntry> entries) {
        return entries.stream().mapToInt(entry -> entry.getWeight().asInt()).sum();
    }

    public static <T extends LegacyWeightedEntry> Optional<T> getWeightedItem(final List<T> entries, final int weight) {
        int remaining = weight;
        for (final T entry : entries) {
            remaining -= entry.getWeight().asInt();
            if (remaining < 0) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    public static int color(final float red, final float green, final float blue) {
        final int r = (int) Math.floor(red * 255.0F);
        final int g = (int) Math.floor(green * 255.0F);
        final int b = (int) Math.floor(blue * 255.0F);
        return (r << 16) | (g << 8) | b;
    }

    public static UUID createInsecureUUID() {
        return Mth.createInsecureUUID(RandomSource.create());
    }

    public static void setUnsaved(final ChunkAccess self, final boolean unsaved) {
        if (unsaved) {
            self.markUnsaved();
        }
    }

    public static com.mojang.math.Transformation identity() {
        return com.mojang.math.Transformation.IDENTITY;
    }

    public static Quaternionf leftRotation(final com.mojang.math.Transformation self) {
        return new Quaternionf(self.leftRotation());
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    public static BlockEntityType<?> blockEntityType(final BlockEntityType.BlockEntitySupplier<?> supplier,
            final Set<Block> blocks, final Type<?> dataType) {
        return new BlockEntityType(supplier, blocks);
    }

    public static SoundEvent pigAmbient() {
        return sound("entity.pig.ambient");
    }

    public static SoundEvent cowAmbient() {
        return sound("entity.cow.ambient");
    }

    public static SoundEvent chickenAmbient() {
        return sound("entity.chicken.ambient");
    }

    public static SoundEvent wolfDeath() {
        return sound("entity.wolf.death");
    }

    public static SoundEvent wolfGrowl() {
        return sound("entity.wolf.growl");
    }

    public static SoundEvent wolfHurt() {
        return sound("entity.wolf.hurt");
    }

    public static SoundEvent wolfWhine() {
        return sound("entity.wolf.whine");
    }

    private static SoundEvent sound(final String path) {
        final Identifier id = Identifier.withDefaultNamespace(path);
        return BuiltInRegistries.SOUND_EVENT.getOptional(id).orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
    }

    public static VillagerProfession profession(final String name) {
        return BuiltInRegistries.VILLAGER_PROFESSION.getValue(
                ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.withDefaultNamespace(name)));
    }

    public static VillagerProfession professionNone() {
        return profession("none");
    }

    public static VillagerProfession professionArmorer() {
        return profession("armorer");
    }

    public static VillagerProfession professionButcher() {
        return profession("butcher");
    }

    public static VillagerProfession professionCartographer() {
        return profession("cartographer");
    }

    public static VillagerProfession professionCleric() {
        return profession("cleric");
    }

    public static VillagerProfession professionFarmer() {
        return profession("farmer");
    }

    public static VillagerProfession professionFisherman() {
        return profession("fisherman");
    }

    public static VillagerProfession professionFletcher() {
        return profession("fletcher");
    }

    public static VillagerProfession professionLeatherworker() {
        return profession("leatherworker");
    }

    public static VillagerProfession professionLibrarian() {
        return profession("librarian");
    }

    public static VillagerProfession professionMason() {
        return profession("mason");
    }

    public static VillagerProfession professionNitwit() {
        return profession("nitwit");
    }

    public static VillagerProfession professionShepherd() {
        return profession("shepherd");
    }

    public static VillagerProfession professionToolsmith() {
        return profession("toolsmith");
    }

    public static VillagerProfession professionWeaponsmith() {
        return profession("weaponsmith");
    }

    public static final class PotionBrewing {
        public static final int BREWING_TIME_SECONDS = 400;
        public static final PotionBrewing EMPTY = new PotionBrewing(List.of(), List.of(), List.of(), List.of());

        public final List<Ingredient> containers;
        public final List<Mix<Potion>> potionMixes;
        public final List<Mix<Item>> containerMixes;
        public final List<LegacyIBrewingRecipe> recipes;

        private PotionBrewing(final List<Ingredient> containers, final List<Mix<Potion>> potionMixes,
                final List<Mix<Item>> containerMixes, final List<LegacyIBrewingRecipe> recipes) {
            this.containers = List.copyOf(containers);
            this.potionMixes = List.copyOf(potionMixes);
            this.containerMixes = List.copyOf(containerMixes);
            this.recipes = List.copyOf(recipes);
        }

        public List<LegacyIBrewingRecipe> getRecipes() {
            return recipes;
        }

        public boolean isInput(final ItemStack stack) {
            return containers.stream().anyMatch(ingredient -> ingredient.test(stack))
                    || recipes.stream().anyMatch(recipe -> recipe.isInput(stack));
        }

        public boolean isIngredient(final ItemStack stack) {
            return isContainerIngredient(stack) || isPotionIngredient(stack);
        }

        private boolean isContainer(final ItemStack stack) {
            return containers.stream().anyMatch(ingredient -> ingredient.test(stack));
        }

        public boolean isContainerIngredient(final ItemStack stack) {
            return containerMixes.stream().anyMatch(mix -> mix.ingredient.test(stack));
        }

        public boolean isPotionIngredient(final ItemStack stack) {
            return potionMixes.stream().anyMatch(mix -> mix.ingredient.test(stack));
        }

        public boolean isBrewablePotion(final Holder<Potion> potion) {
            return potionMixes.stream().anyMatch(mix -> mix.from.equals(potion) || mix.to.equals(potion));
        }

        public boolean hasMix(final ItemStack input, final ItemStack ingredient) {
            return isContainer(input) ? hasContainerMix(input, ingredient) : hasPotionMix(input, ingredient);
        }

        public boolean hasContainerMix(final ItemStack input, final ItemStack ingredient) {
            return containerMixes.stream().anyMatch(mix -> input.getItem() == mix.from.value() && mix.ingredient.test(ingredient));
        }

        public boolean hasPotionMix(final ItemStack input, final ItemStack ingredient) {
            final PotionContents contents = input.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            final Optional<Holder<Potion>> potion = contents.potion();
            return potion.isPresent() && potionMixes.stream().anyMatch(
                    mix -> mix.from.equals(potion.get()) && mix.ingredient.test(ingredient));
        }

        public ItemStack mix(final ItemStack input, final ItemStack ingredient) {
            if (isContainer(input)) {
                for (final Mix<Item> mix : containerMixes) {
                    if (input.getItem() == mix.from.value() && mix.ingredient.test(ingredient)) {
                        return new ItemStack(mix.to.value());
                    }
                }
                return ItemStack.EMPTY;
            }
            final PotionContents contents = input.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            final Optional<Holder<Potion>> potion = contents.potion();
            if (potion.isEmpty()) {
                return ItemStack.EMPTY;
            }
            for (final Mix<Potion> mix : potionMixes) {
                if (mix.from.equals(potion.get()) && mix.ingredient.test(ingredient)) {
                    final ItemStack result = input.copy();
                    result.set(DataComponents.POTION_CONTENTS, contents.withPotion(mix.to));
                    return result;
                }
            }
            return ItemStack.EMPTY;
        }

        public static PotionBrewing bootstrap(final net.minecraft.world.flag.FeatureFlagSet features) {
            return EMPTY;
        }

        public static PotionBrewing bootstrap(final net.minecraft.world.flag.FeatureFlagSet features,
                final net.minecraft.core.RegistryAccess registryAccess) {
            return EMPTY;
        }

        public static void addVanillaMixes(final Builder builder) {
        }

        public static final class Builder {
            public final List<Ingredient> containers = new ArrayList<>();
            public final List<Mix<Potion>> potionMixes = new ArrayList<>();
            public final List<Mix<Item>> containerMixes = new ArrayList<>();
            public final List<LegacyIBrewingRecipe> recipes = new ArrayList<>();
            public final net.minecraft.world.flag.FeatureFlagSet enabledFeatures;

            public Builder(final net.minecraft.world.flag.FeatureFlagSet features) {
                this.enabledFeatures = features;
            }

            public void addContainerRecipe(final Item from, final Item ingredient, final Item to) {
                containerMixes.add(new Mix<>(from.builtInRegistryHolder(), Ingredient.of(ingredient),
                        to.builtInRegistryHolder()));
            }

            public void addContainer(final Item item) {
                containers.add(Ingredient.of(item));
            }

            public void addMix(final Holder<Potion> from, final Item ingredient, final Holder<Potion> to) {
                potionMixes.add(new Mix<>(from, Ingredient.of(ingredient), to));
            }

            public void addStartMix(final Item ingredient, final Holder<Potion> potion) {
                addMix(net.minecraft.world.item.alchemy.Potions.WATER, ingredient,
                        net.minecraft.world.item.alchemy.Potions.MUNDANE);
                addMix(net.minecraft.world.item.alchemy.Potions.AWKWARD, ingredient, potion);
            }

            public void addRecipe(final Ingredient input, final Ingredient ingredient, final ItemStack output) {
                addRecipe(new LegacyBrewingRecipe(input, ingredient, output));
            }

            public void addRecipe(final LegacyIBrewingRecipe recipe) {
                recipes.add(recipe);
            }

            public PotionBrewing build() {
                return new PotionBrewing(containers, potionMixes, containerMixes, recipes);
            }
        }

        public static final class Mix<T> {
            private final Holder<T> from;
            private final Ingredient ingredient;
            private final Holder<T> to;

            public Mix(final Holder<T> from, final Ingredient ingredient, final Holder<T> to) {
                this.from = from;
                this.ingredient = ingredient;
                this.to = to;
            }

            public Holder<T> from() {
                return from;
            }

            public Ingredient ingredient() {
                return ingredient;
            }

            public Holder<T> to() {
                return to;
            }
        }
    }
}
