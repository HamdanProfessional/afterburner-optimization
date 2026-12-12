package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.PacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RunningOnDifferentThreadException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.minecraftforge.event.ForgeEventFactory;
import java.io.IOException;
import java.io.Reader;
import org.joml.Vector3f;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.WorldGenLevel;

public final class LegacyGameHooks {
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST,
            EquipmentSlot.HEAD};
    private static final EquipmentSlot[] OFFHAND_SLOTS = {EquipmentSlot.OFFHAND};
    private static final Codec<ItemStack> STRICT_ITEM_STACK_CODEC = ItemStack.CODEC.validate(ItemStack::validateStrict);

    private LegacyGameHooks() {
    }

    public static NonNullList<ItemStack> armor(final Inventory inventory) {
        return new EquipmentList(inventory.getEquipment(), ARMOR_SLOTS);
    }

    public static NonNullList<ItemStack> offhand(final Inventory inventory) {
        return new EquipmentList(inventory.getEquipment(), OFFHAND_SLOTS);
    }

    public static ItemStack armorItem(final Inventory inventory, final int index) {
        if (index < 0 || index >= ARMOR_SLOTS.length) {
            throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + ARMOR_SLOTS.length);
        }
        return inventory.getEquipment().get(ARMOR_SLOTS[index]);
    }

    public static Inventory inventory(final Player player) {
        return new Inventory(player, new EntityEquipment());
    }

    public static NonNullList<ItemStack> inventoryItems(final Inventory inventory) {
        return inventory.getNonEquipmentItems();
    }

    public static int selectedSlot(final Inventory inventory) {
        return inventory.getSelectedSlot();
    }

    public static MinecraftServer server(final ServerPlayer player) {
        return player.level().getServer();
    }

    public static RecipeManager serverRecipeManager(final ServerLevel level) {
        return level.recipeAccess();
    }

    public static RecipeManager recipeManager(final Level level) {
        if (level instanceof ServerLevel server) {
            return server.recipeAccess();
        }
        if (level != null && level.getServer() != null) {
            return level.getServer().getRecipeManager();
        }
        try {
            final MinecraftServer local = LegacyClient.singleplayerServer();
            if (local != null) {
                return local.getRecipeManager();
            }
        } catch (final LinkageError e) {
        }
        return emptyRecipes();
    }

    private static volatile RecipeManager emptyRecipes;

    public static RecipeManager emptyRecipes() {
        RecipeManager empty = emptyRecipes;
        if (empty == null) {
            final net.minecraft.core.MappedRegistry<Recipe<?>> none = new net.minecraft.core.MappedRegistry<>(
                    Registries.RECIPE, com.mojang.serialization.Lifecycle.stable());
            none.freeze();
            empty = new RecipeManager(HolderLookup.Provider.create(java.util.stream.Stream.of(none)));
            emptyRecipes = empty;
        }
        return empty;
    }

    public static List<RecipeHolder<?>> allRecipesFor(final RecipeManager manager, final RecipeType<?> type) {
        final List<RecipeHolder<?>> out = new ArrayList<>();
        if (manager == null) {
            return out;
        }
        for (final RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value().getType() == type) {
                out.add(holder);
            }
        }
        return out;
    }

    public static Optional<RecipeHolder<?>> recipeByKey(final RecipeManager manager, final Identifier id) {
        return manager == null ? Optional.empty() : manager.byKey(ResourceKey.create(Registries.RECIPE, id));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static ItemStack assemble(final Recipe recipe, final RecipeInput input,
            final HolderLookup.Provider provider) {
        return recipe.assemble(input);
    }

    public static net.minecraft.world.item.crafting.ShapedRecipe shapedRecipe(final String group,
            final net.minecraft.world.item.crafting.CraftingBookCategory category,
            final net.minecraft.world.item.crafting.ShapedRecipePattern pattern, final ItemStack result) {
        return shapedRecipe(group, category, pattern, result, true);
    }

    public static net.minecraft.world.item.crafting.ShapedRecipe shapedRecipe(final String group,
            final net.minecraft.world.item.crafting.CraftingBookCategory category,
            final net.minecraft.world.item.crafting.ShapedRecipePattern pattern, final ItemStack result,
            final boolean showNotification) {
        return new net.minecraft.world.item.crafting.ShapedRecipe(new Recipe.CommonInfo(showNotification),
                new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(category, group), pattern,
                net.minecraft.world.item.ItemStackTemplate.fromStack(result));
    }

    public static net.minecraft.world.item.crafting.ShapelessRecipe shapelessRecipe(final String group,
            final net.minecraft.world.item.crafting.CraftingBookCategory category, final ItemStack result,
            final java.util.List<net.minecraft.world.item.crafting.Ingredient> ingredients) {
        return new net.minecraft.world.item.crafting.ShapelessRecipe(new Recipe.CommonInfo(true),
                new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(category, group),
                net.minecraft.world.item.ItemStackTemplate.fromStack(result), ingredients);
    }

    public static Stream<TagKey<Block>> blockTags(final BlockState state) {
        return state.typeHolder().tags();
    }

    public static Stream<TagKey<Item>> itemTags(final ItemStack stack) {
        return stack.typeHolder().tags();
    }

    public static String descriptionId(final ItemStack stack) {
        return stack.getItem().getDescriptionId();
    }

    public static Component itemDescription(final Item item) {
        return Component.translatable(item.getDescriptionId());
    }

    public static Block orangeTerracotta() {
        return Blocks.DYED_TERRACOTTA.orange();
    }

    public static Block whiteTerracotta() {
        return Blocks.DYED_TERRACOTTA.white();
    }

    public static Item pinkWool() {
        return Items.WOOL.pink();
    }

    public static ItemStack[] ingredientItems(final Ingredient ingredient) {
        return ingredient.items().map(holder -> new ItemStack(holder)).toArray(ItemStack[]::new);
    }

    public static Tag saveItem(final ItemStack stack, final HolderLookup.Provider provider) {
        if (stack.isEmpty()) {
            throw new IllegalStateException("Cannot encode empty ItemStack");
        }
        return ItemStack.CODEC.encodeStart(provider.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
    }

    public static Tag saveItem(final ItemStack stack, final HolderLookup.Provider provider, final Tag prefix) {
        if (stack.isEmpty()) {
            throw new IllegalStateException("Cannot encode empty ItemStack");
        }
        return ItemStack.CODEC.encode(stack, provider.createSerializationContext(NbtOps.INSTANCE), prefix).getOrThrow();
    }

    public static Optional<ItemStack> parseItem(final HolderLookup.Provider provider, final Tag tag) {
        return ItemStack.CODEC.parse(provider.createSerializationContext(NbtOps.INSTANCE), tag).resultOrPartial();
    }

    public static ItemStack parseOptionalItem(final HolderLookup.Provider provider, final CompoundTag tag) {
        return tag.isEmpty() ? ItemStack.EMPTY : parseItem(provider, tag).orElse(ItemStack.EMPTY);
    }

    public static boolean solidRender(final BlockState state, final BlockGetter level, final BlockPos pos) {
        return state.isSolidRender();
    }

    public static int moonPhase(final Level level) {
        final MoonPhase phase = level.environmentAttributes().getDimensionValue(EnvironmentAttributes.MOON_PHASE);
        if (phase != null) {
            return phase.index();
        }
        return (int) ((level.getOverworldClockTime() / 24000L % 8L + 8L) % 8L);
    }

    public static float moonBrightness(final Level level) {
        return DimensionType.MOON_BRIGHTNESS_PER_PHASE[moonPhase(level)];
    }

    public static DifficultyInstance currentDifficultyAt(final Level level, final BlockPos pos) {
        final int x = SectionPos.blockToSectionCoord(pos.getX());
        final int z = SectionPos.blockToSectionCoord(pos.getZ());
        long inhabited = 0L;
        float brightness = 0.0F;
        if (level.hasChunk(x, z)) {
            final LevelChunk chunk = level.getChunkAt(pos);
            inhabited = chunk.getInhabitedTime();
            final MoonPhase phase = level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, pos);
            if (phase != null) {
                brightness = DimensionType.MOON_BRIGHTNESS_PER_PHASE[phase.index()];
            }
        }
        return new DifficultyInstance(level.getDifficulty(), level.getOverworldClockTime(), inhabited, brightness);
    }

    public static ChatFormatting teamColor(final Team team) {
        return team.getColor().map(color -> ChatFormatting.valueOf(color.name())).orElse(null);
    }

    public static ItemEntity dropItem(final Player player, final ItemStack stack, final boolean dropAround) {
        return player.drop(stack, dropAround, Prediction.SERVER_ONLY);
    }

    public static ItemEntity dropItem(final Player player, final ItemStack stack, final boolean dropAround,
            final boolean traceItem) {
        return player.createItemStackToDrop(stack, dropAround, traceItem);
    }

    public static boolean hurt(final LivingEntity entity, final DamageSource source, final float amount) {
        return entity.level() instanceof ServerLevel server && entity.hurtServer(server, source, amount);
    }

    public static BlockPos blockPos(final Vec3i pos) {
        return BlockPos.containing(pos.getX(), pos.getY(), pos.getZ());
    }

    public static int burnTime(final ItemStack stack, final RecipeType<?> recipeType) {
        if (stack.isEmpty()) {
            return 0;
        }
        int burn = stack.getBurnTime(recipeType);
        if (burn == -1) {
            final CookingFuel fuel = stack.get(DataComponents.COOKING_FUEL);
            if (fuel != null && fuel.burnTime() instanceof ResolvableInt.Constant constant) {
                burn = constant.value();
            } else {
                burn = 0;
            }
        }
        return ForgeEventFactory.getItemBurnTime(stack, burn, recipeType);
    }

    public static Direction nearestDirection(final Vec3 vector) {
        return nearestDirection(vector.x, vector.y, vector.z);
    }

    public static Direction nearestDirection(final double x, final double y, final double z) {
        final float fx = (float) x;
        final float fy = (float) y;
        final float fz = (float) z;
        Direction nearest = Direction.NORTH;
        float best = 1.4E-45F;
        for (final Direction direction : Direction.values()) {
            final float dot = fx * direction.getStepX() + fy * direction.getStepY() + fz * direction.getStepZ();
            if (dot > best) {
                best = dot;
                nearest = direction;
            }
        }
        return nearest;
    }

    public static boolean entityTypeIs(final EntityType<?> type, final TagKey<EntityType<?>> tag) {
        return type.builtInRegistryHolder().is(tag);
    }

    public static Stream<TagKey<?>> registryTagNames(final Registry<?> registry) {
        return registry.getTags().map(named -> named.key());
    }

    public static HolderLookup.RegistryLookup<?> registryLookup(final Registry<?> registry) {
        return registry;
    }

    public static Codec<ItemStack> strictItemStackCodec() {
        return STRICT_ITEM_STACK_CODEC;
    }

    public static Codec<ItemStack> singleItemStackCodec() {
        return ItemStack.CODEC;
    }

    public static Holder<Biome> noiseBiome(final BiomeSource source, final int x, final int y, final int z,
            final Climate.Sampler sampler) {
        return source.createResolver(sampler).getNoiseBiome(x, y, z);
    }

    public static Climate.Sampler climateSampler(final RandomState state) {
        return state.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
    }

    public static GameRules gameRules(final Level level) {
        if (level instanceof ServerLevel server) {
            return server.getGameRules();
        }
        final MinecraftServer server = level.getServer();
        return server != null ? server.getGameRules() : ClientGameRules.INSTANCE;
    }

    public static GameRules newGameRules() {
        return new GameRules(BuiltInRegistries.GAME_RULE.listElements().map(Holder::value).toList());
    }

    public static boolean getBoolean(final GameRules rules, final GameRule<Boolean> rule) {
        return LegacyGameRules.read(rules, rule);
    }

    public static int getInt(final GameRules rules, final GameRule<Integer> rule) {
        return LegacyGameRules.read(rules, rule);
    }

    static GameRules clientGameRules() {
        return ClientGameRules.INSTANCE;
    }

    public static boolean hurt(final Entity entity, final DamageSource source, final float amount) {
        return entity.level() instanceof ServerLevel server && entity.hurtServer(server, source, amount);
    }

    public static boolean startRiding(final Entity rider, final Entity vehicle, final boolean force) {
        return rider.startRiding(vehicle, force, false);
    }

    public static EquipmentSlot slotForHand(final InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
    }

    public static boolean hasPermissions(final Player player, final int level) {
        final PermissionSet permissions = player.permissions();
        return permissions instanceof LevelBasedPermissionSet based && based.level().id() >= level;
    }

    public static int operatorPermissionLevel(final MinecraftServer server) {
        return server.operatorUserPermissions().level().id();
    }

    public static Ingredient emptyIngredient() {
        return EmptyIngredient.VALUE;
    }

    public static com.mojang.serialization.Codec<net.minecraft.world.item.crafting.Recipe<?>> recipeCodec() {
        return net.minecraft.world.item.crafting.Recipe.DIRECT_CODEC;
    }

    public static com.mojang.serialization.Codec<?> advancementCodec() {
        return net.minecraft.world.level.storage.loot.predicates.LootItemCondition.CODEC;
    }

    public static net.minecraft.advancements.predicates.ItemPredicate.Builder itemPredicateOf(
            final net.minecraft.advancements.predicates.ItemPredicate.Builder builder, final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag) {
        return builder.of(ANY_TAG_ITEMS, tag);
    }

    private static final net.minecraft.core.HolderGetter<net.minecraft.world.item.Item> ANY_TAG_ITEMS = new net.minecraft.core.HolderGetter<>() {
        @Override
        public java.util.Optional<net.minecraft.core.Holder.Reference<net.minecraft.world.item.Item>> get(
                final net.minecraft.resources.ResourceKey<net.minecraft.world.item.Item> key) {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(key);
        }

        @Override
        public java.util.Optional<net.minecraft.core.HolderSet.Named<net.minecraft.world.item.Item>> get(
                final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> key) {
            java.util.Optional<net.minecraft.core.HolderSet.Named<net.minecraft.world.item.Item>> set;
            try {
                set = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(key);
            } catch (final IllegalStateException unbound) {
                set = java.util.Optional.empty();
            }
            return set.isPresent() ? set
                    : java.util.Optional.of(net.minecraft.core.HolderSet.emptyNamed(net.minecraft.core.registries.BuiltInRegistries.ITEM, key));
        }
    };

    public static net.minecraft.advancements.predicates.ItemPredicate.Builder itemPredicateOf(
            final net.minecraft.advancements.predicates.ItemPredicate.Builder builder, final net.minecraft.world.level.ItemLike... items) {
        return builder.of(net.minecraft.core.registries.BuiltInRegistries.ITEM, items);
    }

    public static Ingredient ingredientFromValues(final java.util.stream.Stream<LegacyIngredientValue> values) {
        final java.util.List<LegacyIngredientValue> all = values.toList();
        if (all.isEmpty()) {
            return emptyIngredient();
        }
        if (all.stream().allMatch(value -> value instanceof LegacyIngredientValue.ItemValue)) {
            return Ingredient.of(all.stream().map(value -> ((LegacyIngredientValue.ItemValue) value).item().getItem()));
        }
        if (all.size() == 1) {
            return all.get(0).ingredient();
        }
        return net.minecraftforge.common.crafting.ingredients.CompoundIngredient.of(all.stream().map(LegacyIngredientValue::ingredient).toArray(Ingredient[]::new));
    }

    private static final class EmptyIngredient {
        static final Ingredient VALUE = create();

        private static Ingredient create() {
            final net.minecraft.core.HolderSet.Named<Item> none = net.minecraft.core.HolderSet.emptyNamed(BuiltInRegistries.ITEM, TagKey.create(
                    net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("afterburner_loader", "legacy_empty")));
            try {
                java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.core.HolderSet.Named.class, java.lang.invoke.MethodHandles.lookup())
                        .findVirtual(net.minecraft.core.HolderSet.Named.class, "bind",
                                java.lang.invoke.MethodType.methodType(void.class, java.util.List.class))
                        .invoke(none, java.util.List.of());
            } catch (final Throwable e) {
                throw new IllegalStateException("Can't make 1.21's empty ingredient", e);
            }
            return Ingredient.of(none);
        }
    }

    public static Ingredient ingredientOf(final ItemStack[] stacks) {
        return Ingredient.of(Arrays.stream(stacks).filter(stack -> !stack.isEmpty()).map(ItemStack::getItem));
    }

    public static Ingredient ingredientOf(final TagKey<Item> tag) {
        return Ingredient.of(BuiltInRegistries.ITEM.get(tag)
                .map(named -> (HolderSet<Item>) named)
                .orElseGet(() -> HolderSet.emptyNamed(BuiltInRegistries.ITEM, tag)));
    }

    public static StructureStart startForStructure(final StructureManager manager, final SectionPos pos,
            final Structure structure, final StructureAccess access) {
        return manager.getStartForStructure(structure, access);
    }

    public static ChatFormatting byId(final int id) {
        if (id < 0) {
            return ChatFormatting.RESET;
        }
        return id < 16 ? ChatFormatting.values()[id] : null;
    }

    public static ChatFormatting byName(final String name) {
        if (name == null) {
            return null;
        }
        final String clean = cleanName(name);
        for (final ChatFormatting formatting : ChatFormatting.values()) {
            if (cleanName(formatting.name()).equals(clean)) {
                return formatting;
            }
        }
        return null;
    }

    public static boolean isColor(final ChatFormatting formatting) {
        return formatting.ordinal() < 16;
    }

    private static String cleanName(final String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    public static ChunkPos chunkPos(final long packed) {
        return ChunkPos.unpack(packed);
    }

    public static ResourceKey<LootTable> defaultLootTable(final EntityType<?> type) {
        return type.getDefaultLootTable().orElse(null);
    }

    public static RecipeHolder<?> recipeHolder(final Identifier id, final Recipe<?> recipe) {
        return new RecipeHolder<>(ResourceKey.create(Registries.RECIPE, id), recipe);
    }

    public static BlockPos respawnPos(final ClientboundSetDefaultSpawnPositionPacket packet) {
        return packet.respawnData().pos();
    }

    private static final class ClientGameRules {
        private static final GameRules INSTANCE = new GameRules(
                BuiltInRegistries.GAME_RULE.listElements().map(Holder::value).toList());

        private ClientGameRules() {
        }
    }

    private static final class EquipmentList extends NonNullList<ItemStack> {
        private final EntityEquipment equipment;
        private final EquipmentSlot[] slots;

        EquipmentList(final EntityEquipment equipment, final EquipmentSlot[] slots) {
            super(new ArrayList<>(), ItemStack.EMPTY);
            this.equipment = equipment;
            this.slots = slots;
        }

        @Override
        public ItemStack get(final int index) {
            return equipment.get(slot(index));
        }

        @Override
        public ItemStack set(final int index, final ItemStack stack) {
            final EquipmentSlot slot = slot(index);
            final ItemStack old = equipment.get(slot);
            equipment.set(slot, stack == null ? ItemStack.EMPTY : stack);
            return old;
        }

        @Override
        public void add(final int index, final ItemStack stack) {
            throw new UnsupportedOperationException("fixed-size equipment view");
        }

        @Override
        public ItemStack remove(final int index) {
            throw new UnsupportedOperationException("fixed-size equipment view");
        }

        @Override
        public int size() {
            return slots.length;
        }

        @Override
        public void clear() {
            for (final EquipmentSlot slot : slots) {
                equipment.set(slot, ItemStack.EMPTY);
            }
        }

        private EquipmentSlot slot(final int index) {
            if (index < 0 || index >= slots.length) {
                throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + slots.length);
            }
            return slots[index];
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object registryRegister(final net.minecraft.core.Registry registry, final String name, final Object value) {
        net.minecraft.core.Registry.register(registry, name,
                LegacyWorldgenHooks.registeredValue(LegacyRecipes.toGame(value)));
        return value;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object registryRegister(final net.minecraft.core.Registry registry, final net.minecraft.resources.Identifier name,
            final Object value) {
        net.minecraft.core.Registry.register(registry, name,
                LegacyWorldgenHooks.registeredValue(LegacyRecipes.toGame(value)));
        return value;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object registryRegister(final net.minecraft.core.Registry registry, final net.minecraft.resources.ResourceKey key,
            final Object value) {
        net.minecraft.core.Registry.register(registry, key,
                LegacyWorldgenHooks.registeredValue(LegacyRecipes.toGame(value)));
        return value;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.core.Holder.Reference registerForHolder(final net.minecraft.core.Registry registry,
            final net.minecraft.resources.Identifier name, final Object value) {
        return net.minecraft.core.Registry.registerForHolder(registry, name,
                LegacyWorldgenHooks.registeredValue(LegacyRecipes.toGame(value)));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.core.Holder.Reference registerForHolder(final net.minecraft.core.Registry registry,
            final net.minecraft.resources.ResourceKey key, final Object value) {
        return net.minecraft.core.Registry.registerForHolder(registry, key,
                LegacyWorldgenHooks.registeredValue(LegacyRecipes.toGame(value)));
    }

    private static final int[] NO_INTS = new int[0];

    public static void addCooldown(final ItemCooldowns cooldowns, final Item item, final int ticks) {
        cooldowns.addCooldown(new ItemStack(item), ticks);
    }

    public static void blockUpdated(final Level level, final BlockPos pos, final Block block) {
        if (!level.isDebug()) {
            level.updateNeighborsAt(pos, block, null);
        }
    }

    public static void blockUpdated(final WorldGenLevel level, final BlockPos pos, final Block block) {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void ensureRunningOnSameThread(final Packet packet, final PacketListener listener,
            final BlockableEventLoop<?> loop) {
        if (loop instanceof MinecraftServer server) {
            PacketUtils.ensureRunningOnSameThread(packet, listener, server.packetProcessor());
        } else if (loop instanceof Minecraft minecraft) {
            PacketUtils.ensureRunningOnSameThread(packet, listener, minecraft.packetProcessor());
        } else if (!loop.isSameThread()) {
            loop.executeIfPossible(() -> ensureRunningOnSameThread(packet, listener, loop));
            throw RunningOnDifferentThreadException.RUNNING_ON_DIFFERENT_THREAD;
        }
    }

    public static ItemStack craftingRemainingItem(final ItemStack stack) {
        final ItemStackTemplate remaining = stack.getItem().getCraftingRemainder();
        return remaining == null ? ItemStack.EMPTY : remaining.create();
    }

    public static Item craftingRemainingItem(final Item item) {
        final ItemStackTemplate remaining = item.getCraftingRemainder();
        return remaining == null ? null : remaining.item().value();
    }

    public static ItemStack craftingRemainingItem(final Item item, final ItemStack stack) {
        final ItemStackTemplate remaining = item.getCraftingRemainder();
        return remaining == null ? ItemStack.EMPTY : remaining.create();
    }

    public static DustColorTransitionOptions dustColorTransition(final Vector3f from, final Vector3f to,
            final float scale) {
        return new DustColorTransitionOptions(ARGB.colorFromVector3f(from) & 0xFFFFFF,
                ARGB.colorFromVector3f(to) & 0xFFFFFF, scale);
    }

    public static DustParticleOptions dustParticle(final Vector3f color, final float scale) {
        return new DustParticleOptions(ARGB.colorFromVector3f(color) & 0xFFFFFF, scale);
    }

    public static <T> T fromJson(final Gson gson, final Reader reader, final Class<T> type, final boolean lenient) {
        try {
            final JsonReader json = new JsonReader(reader);
            json.setStrictness(lenient ? Strictness.LENIENT : Strictness.LEGACY_STRICT);
            final T value = gson.getAdapter(type).read(json);
            if (value == null) {
                throw new JsonParseException("JSON data was null or empty");
            }
            return value;
        } catch (final IOException e) {
            throw new JsonParseException(e);
        }
    }

    public static boolean hasCraftingRemainingItem(final ItemStack stack) {
        return stack.getItem().getCraftingRemainder() != null;
    }

    public static boolean hasCraftingRemainingItem(final Item item) {
        return item.getCraftingRemainder() != null;
    }

    public static boolean hasCraftingRemainingItem(final Item item, final ItemStack stack) {
        return item.getCraftingRemainder() != null;
    }

    public static ItemParticleOption itemParticleOption(final ParticleType<ItemParticleOption> type,
            final ItemStack stack) {
        return new ItemParticleOption(type, ItemStackTemplate.fromStack(stack));
    }

    public static boolean alwaysShow() {
        return false;
    }

    public static void placeItemBackInInventory(final Inventory inventory, final ItemStack stack) {
        inventory.placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    public static Optional<BlockPos> readBlockPos(final CompoundTag tag, final String key) {
        final int[] array = tag.getIntArray(key).orElse(NO_INTS);
        return array.length == 3 ? Optional.of(new BlockPos(array[0], array[1], array[2])) : Optional.empty();
    }

    public static CompoundTag unsafeTag(final CustomData data) {
        final java.lang.reflect.Field field = CustomDataTag.FIELD;
        if (field != null) {
            try {
                return (CompoundTag) field.get(data);
            } catch (final IllegalAccessException e) {
            }
        }
        return data.copyTag();
    }

    public static Tag writeBlockPos(final BlockPos pos) {
        return new IntArrayTag(new int[]{pos.getX(), pos.getY(), pos.getZ()});
    }

    private static final class CustomDataTag {
        private static final java.lang.reflect.Field FIELD = find();

        private CustomDataTag() {
        }

        private static java.lang.reflect.Field find() {
            try {
                final java.lang.reflect.Field field = CustomData.class.getDeclaredField("tag");
                field.setAccessible(true);
                return field;
            } catch (final Throwable e) {
                return null;
            }
        }
    }
}
