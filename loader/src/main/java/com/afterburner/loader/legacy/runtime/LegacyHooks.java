package com.afterburner.loader.legacy.runtime;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Optional;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

import java.io.File;
import java.net.URI;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class LegacyHooks {
    private static final ThreadLocal<Deque<ResourceKey<?>>> MAKING = ThreadLocal.withInitial(ArrayDeque::new);
    private static final Set<String> LEFT_OUT = ConcurrentHashMap.newKeySet();
    private static final Map<String, Block> GAME_BLOCKS = new ConcurrentHashMap<>();
    private static final Map<String, Item> GAME_ITEMS = new ConcurrentHashMap<>();

    public static BlockBehaviour.Properties isViewBlocking(final BlockBehaviour.Properties properties,
            final BlockBehaviour.StatePredicate predicate) {
        return properties.isViewBlocking((state, level, pos, box) -> predicate.test(state, level, pos));
    }

    public static net.minecraft.world.level.saveddata.maps.MapDecorationType newMapDecorationType(final Identifier assetId,
            final boolean showOnItemFrame, final int mapColor, final boolean explorationMapElement, final boolean trackCount) {
        return new net.minecraft.world.level.saveddata.maps.MapDecorationType(assetId, showOnItemFrame, trackCount);
    }

    public static void registrateEntryFailed(final Throwable failure, final Identifier name) throws Throwable {
        if (!leftOutFailure(failure)) {
            throw failure;
        }
        LEFT_OUT.add(name.toString());
        LegacyEvents.LOGGER.warn("{} is not registered, as 26.3 can't make it: {}", name, failure.toString());
        LegacyEvents.LOGGER.debug("{} failed here", name, failure);
    }

    private static boolean leftOutFailure(final Throwable failure) {
        if (failure instanceof LinkageError linkage) {
            return LegacyListenerGuard.gap(linkage);
        }
        if (failure instanceof RuntimeException runtime) {
            if (LegacyListenerGuard.wrappedGap(runtime) != null) {
                return true;
            }
            return leftOutEntry(runtime);
        }
        return false;
    }

    public static void gapCall(final Throwable failure, final String site) throws Throwable {
        if (!leftOutFailure(failure)) {
            throw failure;
        }
        LegacyEvents.LOGGER.warn("1.21 code {} uses something 26.3 lacks ({}); that call is skipped from now on", site,
                LegacyNotices.reason(failure));
        LegacyEvents.LOGGER.debug("{} failed here", site, failure);
    }

    static boolean leftOutEntry(final RuntimeException error) {
        if (!(error instanceof NullPointerException)) {
            return false;
        }
        final String message = error.getMessage();
        if (message == null) {
            return false;
        }
        if (LegacyMissing.unsetStatic(message)) {
            return true;
        }
        if (LEFT_OUT.isEmpty() || !(message.startsWith("Trying to access unbound value") || message.startsWith("Registry Object not present"))) {
            return false;
        }
        for (final String id : LEFT_OUT) {
            if (message.endsWith(" " + id) || message.endsWith(" " + id + "]")) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setPrivateValue(final Class type, final Object instance, final Object value, final String name) {
        Object set = value;
        if (value == null && type == BlockBehaviour.Properties.class && "drops".equals(name)) {
            set = net.minecraftforge.fml.util.ObfuscationReflectionHelper.getPrivateValue(BlockBehaviour.Properties.class, BlockBehaviour.Properties.of(), "drops");
        }
        net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(type, instance, set, name);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object makeEntry(final Supplier<?> creator, final ResourceKey registry, final Identifier name) {
        final Deque<ResourceKey<?>> making = MAKING.get();
        final ResourceKey<?> key = ResourceKey.create(registry, name);
        making.push(key);
        try {
            return made(key, creator.get());
        } finally {
            making.pop();
        }
    }

    private LegacyHooks() {
    }

    public static ModList modList() {
        return null;
    }

    public static <T, I extends T> RegistryObject<I> register(final DeferredRegister<T> register, final String name, final Supplier<? extends I> supplier) {
        final ResourceKey<T> key = register.key(name);
        if (leftOut(key, supplier)) {
            return RegistryObject.create(key.identifier(), register.getRegistryKey(), key.identifier().getNamespace());
        }
        if (register.getRegistryKey().equals(LegacyArmorMaterial.REGISTRY_KEY)) {
            return armorMaterial(register, key, supplier);
        }
        if (legacyTypeRegistry(register.getRegistryKey())) {
            return legacyType(register, name, key, supplier);
        }
        return register.register(name, () -> {
            final Deque<ResourceKey<?>> making = MAKING.get();
            making.push(key);
            try {
                final I entry = registered(supplier.get());
                return made(key, entry);
            } finally {
                making.pop();
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T registered(final Object value) {
        return (T) LegacyWorldgenHooks.registeredValue(LegacyRecipes.toGame(value));
    }

    private static boolean legacyTypeRegistry(final ResourceKey<?> key) {
        return key.equals(Registries.PLACEMENT_MODIFIER_TYPE) || key.equals(Registries.BLOCK_STATE_PROVIDER_TYPE)
                || key.equals(Registries.STRUCTURE_PROCESSOR) || key.equals(Registries.INT_PROVIDER_TYPE)
                || key.equals(Registries.LOOT_FUNCTION_TYPE) || key.equals(Registries.LOOT_CONDITION_TYPE)
                || key.equals(Registries.LOOT_POOL_ENTRY_TYPE);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T, I extends T> RegistryObject<I> legacyType(final DeferredRegister<T> register, final String name,
            final ResourceKey<T> key, final Supplier<? extends I> supplier) {
        final RegistryObject<I> holder = detachedHolder(key, register.getRegistryKey());
        register.register(name, () -> {
            final I value = supplier.get();
            bindLegacyType(holder, value);
            return (I) LegacyWorldgenHooks.registeredValue(value);
        });
        return holder;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <I> RegistryObject<I> detachedHolder(final ResourceKey<?> key, final ResourceKey registry) {
        try {
            final java.lang.reflect.Constructor<RegistryObject> make = RegistryObject.class.getDeclaredConstructor();
            make.setAccessible(true);
            final RegistryObject<I> holder = make.newInstance();
            setHolderField(holder, "name", key.identifier());
            setHolderField(holder, "key", key);
            return holder;
        } catch (final ReflectiveOperationException | RuntimeException e) {
            LegacyEvents.LOGGER.warn("no detached RegistryObject for {}, Forge may replace its value: {}", key.identifier(),
                    e.toString());
            return RegistryObject.createOptional(key.identifier(), registry, key.identifier().getNamespace());
        }
    }

    private static void setHolderField(final RegistryObject<?> holder, final String name, final Object value)
            throws ReflectiveOperationException {
        final java.lang.reflect.Field field = RegistryObject.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(holder, value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bindLegacyType(final RegistryObject holder, final Object value) {
        try {
            final java.lang.reflect.Method bind = RegistryObject.class.getDeclaredMethod("updateReference", Object.class,
                    Supplier.class);
            bind.setAccessible(true);
            bind.invoke(holder, value, (Supplier<net.minecraft.core.Holder<?>>) () -> net.minecraft.core.Holder.direct(value));
        } catch (final ReflectiveOperationException | RuntimeException e) {
            LegacyEvents.LOGGER.warn("a legacy type is made but its RegistryObject stays empty: {}", e.toString());
        }
    }

    private static <T> T made(final ResourceKey<?> key, final T entry) {
        LegacyEquipable.made(key, entry);
        if (entry instanceof net.minecraft.world.item.Item) {
            madeItems = true;
        }
        return entry;
    }

    public static boolean takeMadeItems() {
        final boolean made = madeItems;
        madeItems = false;
        return made;
    }

    private static volatile boolean madeItems;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T, I extends T> RegistryObject<I> armorMaterial(final DeferredRegister<T> register, final ResourceKey<T> key,
            final Supplier<?> supplier) {
        final RegistryObject made = detachedHolder(key, register.getRegistryKey());
        final net.minecraft.core.Holder<LegacyArmorMaterial> holder = LegacyArmorMaterial.register(key.identifier(), supplier);
        try {
            final java.lang.reflect.Method bind = RegistryObject.class.getDeclaredMethod("updateReference", Object.class, Supplier.class);
            bind.setAccessible(true);
            bind.invoke(made, holder.value(), (Supplier<net.minecraft.core.Holder<?>>) () -> holder);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            LegacyEvents.LOGGER.warn("{} is made but its RegistryObject stays empty: {}", key.identifier(), e.toString());
        }
        return made;
    }

    private static boolean leftOut(final ResourceKey<?> key, final Object supplier) {
        final String why = LegacyMissing.standIn(supplier);
        if (why == null) {
            return false;
        }
        LEFT_OUT.add(key.identifier().toString());
        LegacyEvents.LOGGER.warn("{} is not registered, as 26.3 can't make it: {}", key.identifier(), why);
        return true;
    }

    public static <T> void registerEvent(final net.minecraftforge.registries.RegisterEvent event,
            final ResourceKey<? extends net.minecraft.core.Registry<T>> registry, final net.minecraft.resources.Identifier name,
            final Supplier<T> supplier) {
        final ResourceKey<T> key = ResourceKey.create(registry, name);
        if (leftOut(key, supplier)) {
            return;
        }
        event.register(registry, name, () -> {
            final Deque<ResourceKey<?>> making = MAKING.get();
            making.push(key);
            try {
                final T entry = registered(supplier.get());
                return made(key, entry);
            } finally {
                making.pop();
            }
        });
    }

    @SuppressWarnings("unchecked")
    public static <T> net.minecraft.server.packs.metadata.MetadataSectionType<T> metadataType(
            final LegacyMetadataSectionSerializer<T> serializer) {
        final Object given = serializer;
        if (given instanceof net.minecraft.server.packs.metadata.MetadataSectionType<?> type) {
            return (net.minecraft.server.packs.metadata.MetadataSectionType<T>) type;
        }
        if (serializer instanceof LegacyMetadataSectionSerializer.OfType<T> wrapped) {
            return wrapped.type();
        }
        final com.mojang.serialization.Codec<T> codec = net.minecraft.util.ExtraCodecs.JSON.comapFlatMap(json -> {
            try {
                return com.mojang.serialization.DataResult.success(serializer.fromJson(json.getAsJsonObject()));
            } catch (final RuntimeException e) {
                return com.mojang.serialization.DataResult.error(e::toString);
            }
        }, value -> new com.google.gson.JsonObject());
        return new net.minecraft.server.packs.metadata.MetadataSectionType<>(serializer.getMetadataSectionName(), codec);
    }

    public static <T> LegacyMetadataSectionSerializer<T> metadataSerializer(
            final net.minecraft.server.packs.metadata.MetadataSectionType<T> type) {
        return new LegacyMetadataSectionSerializer.OfType<>(type);
    }

    @SuppressWarnings("unchecked")
    private static <T> ResourceKey<T> making(final ResourceKey<?> registry) {
        for (final ResourceKey<?> key : MAKING.get()) {
            if (key.registryKey().equals(registry)) {
                return (ResourceKey<T>) key;
            }
        }
        return null;
    }

    public static Item.Properties newItemProperties() {
        final Item.Properties properties = new Item.Properties();
        final ResourceKey<Item> key = making(Registries.ITEM);
        return key == null ? properties : properties.setId(key);
    }

    public static BlockBehaviour.Properties blockProperties() {
        return withBlockId(BlockBehaviour.Properties.of());
    }

    public static BlockBehaviour.Properties blockPropertiesCopy(final BlockBehaviour block) {
        return withBlockId(BlockBehaviour.Properties.ofFullCopy(block));
    }

    public static BlockBehaviour.Properties blockPropertiesLegacyCopy(final BlockBehaviour block) {
        return withBlockId(BlockBehaviour.Properties.ofLegacyCopy(block));
    }

    private static BlockBehaviour.Properties withBlockId(final BlockBehaviour.Properties properties) {
        final ResourceKey<Block> key = making(Registries.BLOCK);
        return key == null ? properties : properties.setId(key);
    }

    public static BlockItem newBlockItem(final Block block, final Item.Properties properties) {
        return new BlockItem(block, properties.useBlockDescriptionPrefix());
    }

    public static net.minecraft.world.level.block.FlowerBedBlock newFlowerBedBlock(
            final BlockBehaviour.Properties properties) {
        return new MadeFlowerBedBlock(properties);
    }

    public static int flowerBedHeight() {
        return 3;
    }

    private static final class MadeFlowerBedBlock extends net.minecraft.world.level.block.FlowerBedBlock {
        private MadeFlowerBedBlock(final BlockBehaviour.Properties properties) {
            super(properties, 3);
        }
    }

    public static BlockState setBlockState(final net.minecraft.world.level.chunk.ChunkAccess chunk,
            final BlockPos pos, final BlockState state, final boolean moving) {
        return chunk.setBlockState(pos, state, moving ? 3 : 2);
    }

    public static net.minecraft.advancements.predicates.ItemPredicate.Builder itemPredicateWithSubPredicate(
            final net.minecraft.advancements.predicates.ItemPredicate.Builder builder,
            final LegacyItemSubPredicate.Type<?> type, final LegacyItemSubPredicate predicate) {
        return builder;
    }

    public static net.minecraft.world.level.storage.loot.LootPool.Builder lootPoolWhen(
            final net.minecraft.world.level.storage.loot.LootPool.Builder builder,
            final net.minecraft.world.level.storage.loot.predicates.LootItemCondition.Builder condition) {
        return builder.when(net.minecraft.core.Holder.direct(condition.build()));
    }

    public static ConfigTracker configTracker() {
        return null;
    }

    public static boolean hasPermission(final CommandSourceStack source, final int level) {
        final Permission permission = switch (level) {
            case 0 -> null;
            case 1 -> Permissions.COMMANDS_MODERATOR;
            case 2 -> Permissions.COMMANDS_GAMEMASTER;
            case 3 -> Permissions.COMMANDS_ADMIN;
            default -> Permissions.COMMANDS_OWNER;
        };
        return permission == null || source.permissions().hasPermission(permission);
    }

    public static MinecraftServer server(final Entity entity) {
        return entity.level().getServer();
    }

    public static void displayClientMessage(final Player player, final Component message, final boolean actionBar) {
        if (actionBar) {
            player.sendOverlayMessage(message);
        } else {
            player.sendSystemMessage(message);
        }
    }

    public static ClickEvent newClickEvent(final ClickEvent.Action action, final String value) {
        return switch (action) {
            case OPEN_URL -> new ClickEvent.OpenUrl(URI.create(value));
            case OPEN_FILE -> new ClickEvent.OpenFile(value);
            case RUN_COMMAND -> new ClickEvent.RunCommand(value);
            case SUGGEST_COMMAND -> new ClickEvent.SuggestCommand(value);
            case CHANGE_PAGE -> new ClickEvent.ChangePage(parseInt(value));
            case COPY_TO_CLIPBOARD -> new ClickEvent.CopyToClipboard(value);
            default -> new ClickEvent.CopyToClipboard(value);
        };
    }

    private static int parseInt(final String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (final NumberFormatException e) {
            return 1;
        }
    }

    public static HoverEvent newHoverEvent(final HoverEvent.Action action, final Object value) {
        if (value instanceof HoverEvent hover) {
            return hover;
        }
        if (value instanceof Component text) {
            return new HoverEvent.ShowText(text);
        }
        if (value instanceof HoverEvent.EntityTooltipInfo entity) {
            return new HoverEvent.ShowEntity(entity);
        }
        if (value instanceof ItemStack stack) {
            return new HoverEvent.ShowItem(ItemStackTemplate.fromStack(stack));
        }
        return new HoverEvent.ShowText(Component.literal(String.valueOf(value)));
    }

    public static Object hoverValue(final HoverEvent event, final HoverEvent.Action action) {
        if (event == null || event.action() != action) {
            return null;
        }
        if (event instanceof HoverEvent.ShowText text) {
            return text.value();
        }
        if (event instanceof HoverEvent.ShowEntity entity) {
            return entity.entity();
        }
        return event;
    }

    public static HoverEvent.ShowItem newShowItem(final ItemStack stack) {
        return new HoverEvent.ShowItem(ItemStackTemplate.fromStack(stack));
    }

    public static ItemStack showItemStack(final HoverEvent.ShowItem item) {
        return item.item().create();
    }

    public static float cos(final float value) {
        return Mth.cos(value);
    }

    public static float sin(final float value) {
        return Mth.sin(value);
    }

    public static EnumProperty<Direction> directionProperty(final String name) {
        return EnumProperty.create(name, Direction.class);
    }

    public static EnumProperty<Direction> directionProperty(final String name, final Direction... values) {
        return EnumProperty.create(name, Direction.class, values);
    }

    public static EnumProperty<Direction> directionProperty(final String name, final java.util.function.Predicate<Direction> filter) {
        return EnumProperty.create(name, Direction.class, filter);
    }

    public static Integer chatColor(final net.minecraft.ChatFormatting format) {
        final net.minecraft.network.chat.TextColor color = net.minecraft.network.chat.TextColor.fromLegacyFormat(format);
        return color == null ? null : color.getValue();
    }

    public static boolean entityNoCulling(final net.minecraft.world.entity.Entity entity) {
        return false;
    }

    public static net.minecraft.world.level.storage.loot.LootTable emptyLootTable() {
        return net.minecraft.world.level.storage.loot.LootTable.EMPTY;
    }

    public static net.minecraft.world.phys.AABB entityBoundingBoxForCulling(final net.minecraft.world.entity.Entity entity) {
        return entity.getBoundingBox();
    }

    public static net.minecraftforge.fml.loading.LoadingModList loadingModList() {
        return null;
    }

    public static net.minecraftforge.fml.loading.moddiscovery.ModFileInfo loadingModListGetModFileById(
            final net.minecraftforge.fml.loading.LoadingModList ignored, final String modId) {
        return net.minecraftforge.fml.loading.LoadingModList.getModFileById(modId);
    }

    public static java.util.List<?> loadingModListGetMods(final net.minecraftforge.fml.loading.LoadingModList ignored) {
        return net.minecraftforge.fml.loading.LoadingModList.getMods();
    }

    public static java.util.List<?> loadingModListGetModFiles(final net.minecraftforge.fml.loading.LoadingModList ignored) {
        return net.minecraftforge.fml.loading.LoadingModList.getModFiles();
    }

    public static InteractionResult resultOfHolder(final LegacyInteractionResultHolder<?> holder) {
        return LegacyInteractionResultHolder.result(holder);
    }

    public static LegacyInteractionResultHolder<?> holderOfResult(final InteractionResult result) {
        return LegacyInteractionResultHolder.of(result);
    }

    public static InteractionResult resultOfItemUse(final LegacyItemInteractionResult result) {
        return result == null ? InteractionResult.PASS : result.result();
    }

    public static LegacyItemInteractionResult itemUseResultOf(final InteractionResult result) {
        return LegacyItemInteractionResult.of(result);
    }

    public static InteractionResult sidedSuccess(final boolean clientSide) {
        return clientSide ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    public static int packVersion(final net.minecraft.WorldVersion version, final PackType type) {
        return version.packVersion(type).major();
    }

    public static net.minecraft.server.packs.metadata.pack.PackMetadataSection newPackMetadata(final Component description,
            final int packFormat) {
        return newPackMetadata(description, packFormat, Optional.empty());
    }

    public static net.minecraft.server.packs.metadata.pack.PackMetadataSection newPackMetadata(final Component description,
            final int packFormat, final Optional<net.minecraft.util.InclusiveRange<Integer>> supported) {
        int min = packFormat;
        int max = packFormat;
        if (supported.isPresent()) {
            min = Math.min(min, supported.get().minInclusive());
            max = Math.max(max, supported.get().maxInclusive());
        }
        net.minecraft.server.packs.metadata.pack.PackFormat high = net.minecraft.server.packs.metadata.pack.PackFormat.of(max);
        final net.minecraft.WorldVersion version = net.minecraft.SharedConstants.getCurrentVersion();
        for (final PackType type : PackType.values()) {
            final net.minecraft.server.packs.metadata.pack.PackFormat current = version.packVersion(type);
            if (current.compareTo(high) > 0) {
                high = current;
            }
        }
        net.minecraft.server.packs.metadata.pack.PackFormat low = net.minecraft.server.packs.metadata.pack.PackFormat.of(min);
        if (low.compareTo(high) > 0) {
            low = high;
        }
        return new net.minecraft.server.packs.metadata.pack.PackMetadataSection(description, new net.minecraft.util.InclusiveRange<>(low, high));
    }

    private static final ThreadLocal<int[]> BUILDING_TAB = ThreadLocal.withInitial(() -> new int[1]);

    public static net.minecraft.world.item.CreativeModeTab.Builder displayItems(final net.minecraft.world.item.CreativeModeTab.Builder builder,
            final net.minecraft.world.item.CreativeModeTab.DisplayItemsGenerator generator) {
        return builder.displayItems((parameters, output) -> {
            final int[] depth = BUILDING_TAB.get();
            depth[0]++;
            try {
                generator.accept(parameters, (stack, visibility) -> {
                    if (!stack.isEmpty()) {
                        output.accept(stack, visibility);
                    }
                });
            } catch (final RuntimeException | LinkageError e) {
                LegacyEvents.LOGGER.warn("A 1.21 creative tab could not list all its items; it shows the ones it listed", e);
            } finally {
                depth[0]--;
            }
        });
    }

    public static Object registryObjectGet(final net.minecraftforge.registries.RegistryObject<?> object) {
        try {
            return object.get();
        } catch (final NullPointerException e) {
            if (BUILDING_TAB.get()[0] == 0 || !LEFT_OUT.contains(object.getId().toString()) || object.getKey() == null) {
                throw e;
            }
            final Identifier registry = object.getKey().registry();
            if (registry.equals(net.minecraft.core.registries.Registries.ITEM.identifier())) {
                return net.minecraft.world.item.Items.AIR;
            }
            if (registry.equals(net.minecraft.core.registries.Registries.BLOCK.identifier())) {
                return net.minecraft.world.level.block.Blocks.AIR;
            }
            throw e;
        }
    }

    public static Vec3 center(final BlockPos pos) {
        return Vec3.atCenterOf(pos);
    }

    public static <T extends Entity> Entity createEntity(final EntityType<T> type, final Level level) {
        return type.create(level, EntitySpawnReason.EVENT);
    }

    public static VillagerProfession villagerProfession(final VillagerData data) {
        return data.profession().value();
    }

    public static long dayTime(final Level level) {
        return level.getDefaultClockTime();
    }

    public static int minBuildHeight(final Level level) {
        return level.getMinY();
    }

    public static int maxBuildHeight(final Level level) {
        return level.getMaxY() + 1;
    }

    public static int lightBlock(final BlockState state, final net.minecraft.world.level.BlockGetter level, final BlockPos pos) {
        return state.getLightDampening();
    }

    public static Map<Property<?>, Comparable<?>> blockValues(final BlockState state) {
        final Map<Property<?>, Comparable<?>> values = new HashMap<>();
        state.getValues().forEach(value -> values.put(value.property(), value.value()));
        return values;
    }

    public static ChunkPos chunkPos(final BlockPos pos) {
        return ChunkPos.containing(pos);
    }

    public static Identifier recipeId(final RecipeHolder<?> holder) {
        return holder.id().identifier();
    }

    public static UUID ownerUuid(final TamableAnimal animal) {
        final EntityReference<?> reference = animal.getOwnerReference();
        return reference == null ? null : reference.getUUID();
    }

    public static Map<Identifier, Resource> listResources(final ResourceManager manager, final String path,
            final Predicate<Identifier> filter) {
        return manager.listResources(path, filter::test);
    }

    public static void openFile(final Util.OS os, final File file) {
        try {
            java.awt.Desktop.getDesktop().open(file);
        } catch (final Exception | LinkageError e) {
        }
    }

    public static boolean allowedChatCharacter(final char character) {
        return StringUtil.isAllowedChatCharacter(character);
    }

    public static void containerListenerAdd(final Object container, final LegacyContainerListener listener) {
    }

    public static void containerListenerRemove(final Object container, final LegacyContainerListener listener) {
    }

    public static String clickValue(final ClickEvent event) {
        if (event instanceof ClickEvent.OpenUrl url) {
            return url.uri().toString();
        }
        if (event instanceof ClickEvent.OpenFile file) {
            return file.path();
        }
        if (event instanceof ClickEvent.RunCommand command) {
            return command.command();
        }
        if (event instanceof ClickEvent.SuggestCommand command) {
            return command.command();
        }
        if (event instanceof ClickEvent.ChangePage page) {
            return String.valueOf(page.page());
        }
        if (event instanceof ClickEvent.CopyToClipboard copy) {
            return copy.value();
        }
        return "";
    }

    public static Style withFont(final Style style, final Identifier font) {
        return style.withFont(new FontDescription.Resource(font));
    }

    public static void removeTag(final CompoundTag tag, final String key) {
        tag.remove(key);
    }

    public static net.minecraft.tags.TagKey<?> vanillaTag(final String registry, final String field) {
        return net.minecraft.tags.TagKey.create(ResourceKey.createRegistryKey(Identifier.withDefaultNamespace(registry)),
                Identifier.withDefaultNamespace(field.toLowerCase(java.util.Locale.ROOT)));
    }

    private static final java.util.Map<String, net.minecraft.core.Registry<?>> MISSING_REGISTRIES = new java.util.concurrent.ConcurrentHashMap<>();

    public static ResourceKey<? extends net.minecraft.core.Registry<?>> missingRegistryKey(final String field) {
        return ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("afterburner_legacy", "missing/" + field.toLowerCase(java.util.Locale.ROOT)));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.core.Registry<?> missingRegistry(final String field) {
        return MISSING_REGISTRIES.computeIfAbsent(field,
                f -> new net.minecraft.core.MappedRegistry(missingRegistryKey(f), com.mojang.serialization.Lifecycle.stable()));
    }

    public static EntityType<?> entityTypeArmorStand() {
        return EntityTypes.ARMOR_STAND;
    }

    public static EntityType<?> entityTypePlayer() {
        return EntityTypes.PLAYER;
    }

    public static EntityType<?> entityTypeWolf() {
        return EntityTypes.WOLF;
    }

    public static <T extends Entity> EntityType<T> buildEntityType(final EntityType.Builder<T> builder, final String id) {
        return builder.build(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.parse(id)));
    }

    public static Identifier overworldEffects() {
        return Identifier.withDefaultNamespace("overworld");
    }

    public static Identifier netherEffects() {
        return Identifier.withDefaultNamespace("the_nether");
    }

    public static Identifier endEffects() {
        return Identifier.withDefaultNamespace("the_end");
    }

    public static PushReaction pushReactionDestroy() {
        return PushReaction.POPPED;
    }

    public static String recipeGroup(final Recipe<?> recipe) {
        return "";
    }

    public static boolean recipeShowNotification(final Recipe<?> recipe) {
        return true;
    }

    public static net.minecraft.world.item.crafting.PlacementInfo recipePlacementInfo(final Recipe<?> recipe) {
        return net.minecraft.world.item.crafting.PlacementInfo.NOT_PLACEABLE;
    }

    public static net.minecraft.world.item.crafting.RecipeBookCategory recipeBookCategory(final Recipe<?> recipe) {
        return net.minecraft.world.item.crafting.RecipeBookCategories.CRAFTING_MISC;
    }

    public static Block gameBlock(final String name) {
        final Block block = GAME_BLOCKS.get(name);
        return block != null ? block : GAME_BLOCKS.computeIfAbsent(name, n -> gameConstant(BuiltInRegistries.BLOCK,
                "net.minecraft.world.level.block.Blocks", "net.minecraft.world.level.block.Block", n));
    }

    public static Item gameItem(final String name) {
        final Item item = GAME_ITEMS.get(name);
        return item != null ? item : GAME_ITEMS.computeIfAbsent(name, n -> gameConstant(BuiltInRegistries.ITEM,
                "net.minecraft.world.item.Items", "net.minecraft.world.item.Item", n));
    }

    public static net.minecraftforge.common.ToolAction toolAction(final String name) {
        return net.minecraftforge.common.ToolAction.get("HOE_TILL".equals(name) ? "till" : name.toLowerCase(Locale.ROOT));
    }

    public static Set<net.minecraftforge.common.ToolAction> toolActions(final String name) {
        return switch (name) {
            case "DEFAULT_AXE_ACTIONS" -> Set.of(toolAction("AXE_DIG"), toolAction("AXE_STRIP"),
                    toolAction("AXE_SCRAPE"), toolAction("AXE_WAX_OFF"));
            case "DEFAULT_HOE_ACTIONS" -> Set.of(toolAction("HOE_DIG"), toolAction("HOE_TILL"));
            case "DEFAULT_SHOVEL_ACTIONS" -> Set.of(toolAction("SHOVEL_DIG"), toolAction("SHOVEL_FLATTEN"));
            case "DEFAULT_PICKAXE_ACTIONS" -> Set.of(toolAction("PICKAXE_DIG"));
            case "DEFAULT_SWORD_ACTIONS" -> Set.of(toolAction("SWORD_DIG"), toolAction("SWORD_SWEEP"));
            case "DEFAULT_SHIELD_ACTIONS" -> Set.of(toolAction("SHIELD_BLOCK"));
            default -> Set.of();
        };
    }

    private static <T> T gameConstant(final Registry<T> registry, final String owner, final String type, final String name) {
        final Optional<T> value = registry.getOptional(Identifier.withDefaultNamespace(name.toLowerCase(Locale.ROOT)));
        if (value.isEmpty()) {
            throw new NoSuchFieldError("Class " + owner + " does not have member field '" + type + " " + name + "'");
        }
        return value.get();
    }

    public static java.net.URL classResource(final Class<?> type, final String name) {
        final java.net.URL found = type.getResource(name);
        if (found != null || name == null || name.isEmpty()) {
            return found;
        }
        try {
            final Module module = type.getModule();
            if (!module.isNamed() || module.getLayer() == null) {
                return null;
            }
            final java.util.Optional<java.net.URI> location = module.getLayer().configuration().findModule(module.getName())
                    .flatMap(resolved -> resolved.reference().location());
            if (location.isEmpty() || !"file".equalsIgnoreCase(location.get().getScheme())) {
                return null;
            }
            String entry = name.startsWith("/") ? name.substring(1)
                    : type.getPackageName().replace('.', '/') + (type.getPackageName().isEmpty() ? "" : "/") + name;
            while (entry.endsWith("/")) {
                entry = entry.substring(0, entry.length() - 1);
            }
            if (entry.isEmpty()) {
                return null;
            }
            final java.nio.file.Path root = java.nio.file.Path.of(location.get());
            if (java.nio.file.Files.isDirectory(root)) {
                final java.nio.file.Path folder = root.resolve(entry);
                return java.nio.file.Files.isDirectory(folder) ? folder.toUri().toURL() : null;
            }
            final String prefix = entry + "/";
            try (java.util.jar.JarFile jar = new java.util.jar.JarFile(root.toFile())) {
                if (jar.getEntry(prefix) == null && jar.stream().noneMatch(e -> e.getName().startsWith(prefix))) {
                    return null;
                }
            }
            return java.net.URI.create("jar:" + location.get() + "!/" + prefix).toURL();
        } catch (final java.io.IOException | RuntimeException e) {
            return null;
        }
    }
}
