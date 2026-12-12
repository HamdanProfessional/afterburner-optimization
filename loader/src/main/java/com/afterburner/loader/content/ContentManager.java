package com.afterburner.loader.content;

import com.afterburner.loader.api.content.BlockBehaviors;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.api.content.EffectBehaviors;
import com.afterburner.loader.api.content.EffectSpec;
import com.afterburner.loader.api.content.FluidBehaviors;
import com.afterburner.loader.api.content.FluidSpec;
import com.afterburner.loader.api.content.ItemBehaviors;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.content.block.BlockLogic;
import com.afterburner.loader.content.item.ItemComponents;
import com.afterburner.loader.content.loot.LootRules;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class ContentManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final ContentManager INSTANCE = new ContentManager();

    public static final Gson SPEC_GSON = new GsonBuilder().serializeSpecialFloatingPointValues().create();

    public enum Type { BLOCK, ITEM, FLUID, EFFECT }

    public record Definition(Type type, Identifier hotId, String owner, Object spec, Object behaviors,
                             @Nullable ItemBehaviors itemBehaviors) {
    }

    public record RemoteBinding(String type, String hotId, String slotId, String spec) {
    }

    private final SlotAllocations allocations = new SlotAllocations();
    private final Map<Identifier, Definition> definitions = new LinkedHashMap<>();
    private final Map<Identifier, BlockSlot> blocks = new ConcurrentHashMap<>();
    private final Map<Identifier, ItemSlot> items = new ConcurrentHashMap<>();
    private final Map<Identifier, FluidSlot> fluids = new ConcurrentHashMap<>();
    private final Map<Identifier, FluidSlot> buckets = new ConcurrentHashMap<>();
    private final Map<Identifier, EffectSlot> effects = new ConcurrentHashMap<>();
    private final Map<String, Contributions> contributions = new ConcurrentHashMap<>();

    private final AtomicInteger contentRevision = new AtomicInteger();
    private final AtomicInteger bindingRevision = new AtomicInteger();
    private volatile boolean remote;
    private volatile @Nullable MinecraftServer server;
    private volatile Supplier<HolderLookup.@Nullable Provider> clientProvider = () -> null;
    private volatile @Nullable List<ItemSlot> allItemSlots;

    private ContentManager() {
        LootRules.setResolvers(this::resolveId, this::lootTablePattern);
    }

    public static ContentManager get() {
        return INSTANCE;
    }

    public void setServer(final @Nullable MinecraftServer server) {
        this.server = server;
        refreshAllItems();
    }

    public void setClientProvider(final Supplier<HolderLookup.@Nullable Provider> provider) {
        this.clientProvider = provider;
    }

    public HolderLookup.@Nullable Provider provider() {
        final MinecraftServer current = server;
        if (current != null) {
            return current.registryAccess();
        }
        return clientProvider.get();
    }

    public int contentRevision() {
        return contentRevision.get();
    }

    public int bindingRevision() {
        return bindingRevision.get();
    }

    void contributionsChanged() {
        contentRevision.incrementAndGet();
    }

    private void bindingsChanged() {
        bindingRevision.incrementAndGet();
        contentRevision.incrementAndGet();
    }

    public void tick() {
        ensureComponentBindings();
        allocations.saveIfDirty();
    }

    public synchronized BlockSlot defineBlock(final String owner, final Identifier hotId, final BlockSpec spec,
                                              final BlockBehaviors behaviors, final ItemBehaviors itemBehaviors) {
        final Definition definition = new Definition(Type.BLOCK, hotId, owner, spec, behaviors, itemBehaviors);
        add(definition);
        return blocks.get(hotId);
    }

    public synchronized ItemSlot defineItem(final String owner, final Identifier hotId, final ItemSpec spec,
                                            final ItemBehaviors behaviors) {
        add(new Definition(Type.ITEM, hotId, owner, spec, behaviors, null));
        return items.get(hotId);
    }

    public synchronized FluidSlot defineFluid(final String owner, final Identifier hotId, final FluidSpec spec,
                                              final FluidBehaviors behaviors) {
        add(new Definition(Type.FLUID, hotId, owner, spec, behaviors, null));
        return fluids.get(hotId);
    }

    public synchronized EffectSlot defineEffect(final String owner, final Identifier hotId, final EffectSpec spec,
                                                final EffectBehaviors behaviors) {
        add(new Definition(Type.EFFECT, hotId, owner, spec, behaviors, null));
        return effects.get(hotId);
    }

    private void add(final Definition definition) {
        if (definitions.containsKey(definition.hotId()) || buckets.containsKey(definition.hotId())) {
            throw new IllegalStateException("Hot content '" + definition.hotId() + "' is already registered");
        }
        definitions.put(definition.hotId(), definition);
        try {
            if (remote) {
                attachRemote(definition);
            } else {
                bindLocal(definition);
            }
        } catch (final RuntimeException e) {
            definitions.remove(definition.hotId());
            throw e;
        }
        bindingsChanged();
    }

    public synchronized @Nullable Definition definition(final Identifier hotId) {
        return definitions.get(hotId);
    }

    public synchronized List<Definition> definitions() {
        return List.copyOf(definitions.values());
    }

    public synchronized void removeOwner(final String owner) {
        boolean any = false;
        for (final Definition definition : List.copyOf(definitions.values())) {
            if (!definition.owner().equals(owner)) {
                continue;
            }
            definitions.remove(definition.hotId());
            any = true;
            if (remote) {
                detachRemote(definition);
            } else {
                unbindLocal(definition);
            }
        }
        final Contributions removed = contributions.remove(owner);
        LootRules.removeOwner(owner);
        HotCalls.reset(owner + ":");
        if (any) {
            bindingsChanged();
        } else if (removed != null && !removed.isEmpty()) {
            contributionsChanged();
        }
    }

    public Contributions contributions(final String owner) {
        return contributions.computeIfAbsent(owner, id -> new Contributions(id, this::contributionsChanged));
    }

    public Collection<Contributions> allContributions() {
        return List.copyOf(contributions.values());
    }

    private void bindLocal(final Definition definition) {
        final Identifier hotId = definition.hotId();
        final String owner = definition.owner();
        switch (definition.type()) {
            case BLOCK -> {
                final BlockSpec spec = (BlockSpec) definition.spec();
                final BlockKind kind = BlockKind.byId(spec.kind);
                final List<BlockSlot> pool = ContentRegistration.blockSlots(kind);
                final BlockSlot slot = pool.get(choose(kind.id(), hotId, pool));
                slot.bind(hotId, owner, spec, (BlockBehaviors) definition.behaviors());
                slot.item().bind(hotId, owner, blockItemSpec(spec), behaviorsOrEmpty(definition.itemBehaviors()));
                refreshItem(slot.item());
                blocks.put(hotId, slot);
            }
            case ITEM -> {
                final List<ItemSlot> pool = ContentRegistration.itemSlots();
                final ItemSlot slot = pool.get(choose("item", hotId, pool));
                slot.bind(hotId, owner, (ItemSpec) definition.spec(), (ItemBehaviors) definition.behaviors());
                refreshItem(slot);
                items.put(hotId, slot);
            }
            case FLUID -> {
                final FluidSpec spec = (FluidSpec) definition.spec();
                final List<FluidSlot> pool = ContentRegistration.fluidSlots();
                final FluidSlot slot = pool.get(choose("fluid", hotId, pool));
                slot.bind(hotId, owner, spec, (FluidBehaviors) definition.behaviors());
                final Identifier bucketId = bucketId(hotId);
                slot.bucket().bind(bucketId, owner, bucketSpec(spec), new ItemBehaviors());
                refreshItem(slot.bucket());
                fluids.put(hotId, slot);
                buckets.put(bucketId, slot);
            }
            case EFFECT -> {
                final List<EffectSlot> pool = ContentRegistration.effectSlots();
                final EffectSlot slot = pool.get(choose("effect", hotId, pool));
                slot.bind(hotId, owner, (EffectSpec) definition.spec(), (EffectBehaviors) definition.behaviors());
                effects.put(hotId, slot);
            }
        }
    }

    private void unbindLocal(final Definition definition) {
        final Identifier hotId = definition.hotId();
        switch (definition.type()) {
            case BLOCK -> {
                final BlockSlot slot = blocks.remove(hotId);
                if (slot != null) {
                    slot.unbind();
                    slot.item().unbind();
                    refreshItem(slot.item());
                }
            }
            case ITEM -> {
                final ItemSlot slot = items.remove(hotId);
                if (slot != null) {
                    slot.unbind();
                    refreshItem(slot);
                }
            }
            case FLUID -> {
                final FluidSlot slot = fluids.remove(hotId);
                buckets.remove(bucketId(hotId));
                if (slot != null) {
                    slot.unbind();
                    slot.bucket().unbind();
                    refreshItem(slot.bucket());
                }
            }
            case EFFECT -> {
                final EffectSlot slot = effects.remove(hotId);
                if (slot != null) {
                    slot.unbind();
                }
            }
        }
    }

    private <S extends ContentSlot<?, ?>> int choose(final String pool, final Identifier hotId, final List<S> slots) {
        if (slots.isEmpty()) {
            throw new IllegalStateException(ContentRegistration.hasPools()
                    ? "The '" + pool + "' slot pool is empty; set its size in " + SlotConfig.file() + " and restart the game"
                    : "This game started without hot mods, so it has no content slots (they are only registered then, so "
                            + "players without Afterburner Loader can join); restart the game to use this hot mod's "
                            + "blocks, items, fluids and effects");
        }
        final int index = allocations.choose(pool, hotId.toString(), slots.size(), i -> !slots.get(i).isBound());
        if (index < 0) {
            final int grown = SlotConfig.grow(pool, slots.size());
            throw new IllegalStateException(grown > slots.size()
                    ? "All " + slots.size() + " '" + pool + "' slots are in use. The pool now has " + grown + " slots in "
                            + SlotConfig.file() + "; restart the game to use them (clients joining a server pick up its sizes)"
                    : "All " + slots.size() + " '" + pool + "' slots are in use, the most a pool can have");
        }
        return index;
    }

    private static ItemBehaviors behaviorsOrEmpty(final @Nullable ItemBehaviors behaviors) {
        return behaviors != null ? behaviors : new ItemBehaviors();
    }

    static ItemSpec blockItemSpec(final BlockSpec spec) {
        final ItemSpec item = spec.item != null ? spec.item : new ItemSpec();
        if (item.name == null) {
            item.name = spec.name;
        }
        return item;
    }

    static ItemSpec bucketSpec(final FluidSpec spec) {
        final ItemSpec bucket = new ItemSpec();
        bucket.name = spec.bucketName != null ? spec.bucketName
                : (spec.name != null ? spec.name + " Bucket" : null);
        bucket.texture = spec.bucketTexture;
        bucket.maxStackSize = 1;
        return bucket;
    }

    public static Identifier bucketId(final Identifier fluidId) {
        return Identifier.fromNamespaceAndPath(fluidId.getNamespace(), fluidId.getPath() + "_bucket");
    }

    private void attachRemote(final Definition definition) {
        final ContentSlot<?, ?> slot = boundSlot(definition.type(), definition.hotId());
        if (slot != null) {
            attach(slot, definition);
        }
    }

    private void detachRemote(final Definition definition) {
        final ContentSlot<?, ?> slot = boundSlot(definition.type(), definition.hotId());
        if (slot != null) {
            slot.detachBehaviors();
            if (slot instanceof BlockSlot block) {
                block.item().detachBehaviors();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void attach(final ContentSlot<?, ?> slot, final Definition definition) {
        ((ContentSlot<Object, Object>) slot).attachBehaviors(definition.behaviors());
        if (slot instanceof BlockSlot block && definition.itemBehaviors() != null) {
            block.item().attachBehaviors(definition.itemBehaviors());
        }
    }

    private @Nullable ContentSlot<?, ?> boundSlot(final Type type, final Identifier hotId) {
        return switch (type) {
            case BLOCK -> blocks.get(hotId);
            case ITEM -> items.get(hotId);
            case FLUID -> fluids.get(hotId);
            case EFFECT -> effects.get(hotId);
        };
    }

    public List<RemoteBinding> remoteBindings() {
        final List<RemoteBinding> out = new ArrayList<>();
        blocks.forEach((id, slot) -> out.add(new RemoteBinding("block", id.toString(), slot.id().toString(),
                SPEC_GSON.toJson(slot.spec()))));
        items.forEach((id, slot) -> out.add(new RemoteBinding("item", id.toString(), slot.id().toString(),
                SPEC_GSON.toJson(slot.spec()))));
        fluids.forEach((id, slot) -> out.add(new RemoteBinding("fluid", id.toString(), slot.id().toString(),
                SPEC_GSON.toJson(slot.spec()))));
        effects.forEach((id, slot) -> out.add(new RemoteBinding("effect", id.toString(), slot.id().toString(),
                SPEC_GSON.toJson(slot.spec()))));
        return out;
    }

    public synchronized void applyRemote(final List<RemoteBinding> bindings) {
        remote = true;
        unbindAllSlots();
        final Map<Identifier, BlockSlot> blockSlots = new LinkedHashMap<>();
        for (final BlockSlot slot : ContentRegistration.blockSlots()) {
            blockSlots.put(slot.id(), slot);
        }
        for (final RemoteBinding binding : bindings) {
            try {
                final Identifier hotId = Identifier.parse(binding.hotId());
                final Identifier slotId = Identifier.parse(binding.slotId());
                final Definition local = definitions.get(hotId);
                switch (binding.type()) {
                    case "block" -> {
                        final BlockSlot slot = blockSlots.get(slotId);
                        if (slot == null) {
                            continue;
                        }
                        final BlockSpec spec = SPEC_GSON.fromJson(binding.spec(), BlockSpec.class);
                        slot.bind(hotId, null, spec, local != null && local.type() == Type.BLOCK
                                ? (BlockBehaviors) local.behaviors() : new BlockBehaviors());
                        slot.item().bind(hotId, null, blockItemSpec(spec), local != null && local.type() == Type.BLOCK
                                ? behaviorsOrEmpty(local.itemBehaviors()) : new ItemBehaviors());
                        refreshItem(slot.item());
                        blocks.put(hotId, slot);
                    }
                    case "item" -> {
                        final ItemSlot slot = findSlot(ContentRegistration.itemSlots(), slotId);
                        if (slot == null) {
                            continue;
                        }
                        slot.bind(hotId, null, SPEC_GSON.fromJson(binding.spec(), ItemSpec.class),
                                local != null && local.type() == Type.ITEM ? (ItemBehaviors) local.behaviors() : new ItemBehaviors());
                        refreshItem(slot);
                        items.put(hotId, slot);
                    }
                    case "fluid" -> {
                        final FluidSlot slot = findSlot(ContentRegistration.fluidSlots(), slotId);
                        if (slot == null) {
                            continue;
                        }
                        final FluidSpec spec = SPEC_GSON.fromJson(binding.spec(), FluidSpec.class);
                        slot.bind(hotId, null, spec, local != null && local.type() == Type.FLUID
                                ? (FluidBehaviors) local.behaviors() : new FluidBehaviors());
                        final Identifier bucketId = bucketId(hotId);
                        slot.bucket().bind(bucketId, null, bucketSpec(spec), new ItemBehaviors());
                        refreshItem(slot.bucket());
                        fluids.put(hotId, slot);
                        buckets.put(bucketId, slot);
                    }
                    case "effect" -> {
                        final EffectSlot slot = findSlot(ContentRegistration.effectSlots(), slotId);
                        if (slot == null) {
                            continue;
                        }
                        slot.bind(hotId, null, SPEC_GSON.fromJson(binding.spec(), EffectSpec.class),
                                local != null && local.type() == Type.EFFECT ? (EffectBehaviors) local.behaviors() : new EffectBehaviors());
                        effects.put(hotId, slot);
                    }
                    default -> LOGGER.warn("Unknown synced content type {}", binding.type());
                }
            } catch (final RuntimeException e) {
                LOGGER.warn("Could not apply synced content {} -> {}", binding.hotId(), binding.slotId(), e);
            }
        }
        bindingsChanged();
    }

    public synchronized void leaveRemote() {
        if (!remote) {
            return;
        }
        remote = false;
        unbindAllSlots();
        for (final Definition definition : List.copyOf(definitions.values())) {
            try {
                bindLocal(definition);
            } catch (final RuntimeException e) {
                LOGGER.error("Could not re-bind {}", definition.hotId(), e);
            }
        }
        bindingsChanged();
    }

    private void unbindAllSlots() {
        for (final BlockSlot slot : blocks.values()) {
            slot.unbind();
            slot.item().unbind();
            refreshItem(slot.item());
        }
        for (final ItemSlot slot : items.values()) {
            slot.unbind();
            refreshItem(slot);
        }
        for (final FluidSlot slot : fluids.values()) {
            slot.unbind();
            slot.bucket().unbind();
            refreshItem(slot.bucket());
        }
        for (final EffectSlot slot : effects.values()) {
            slot.unbind();
        }
        blocks.clear();
        items.clear();
        fluids.clear();
        buckets.clear();
        effects.clear();
    }

    private static <S extends ContentSlot<?, ?>> @Nullable S findSlot(final List<S> slots, final Identifier id) {
        for (final S slot : slots) {
            if (slot.id().equals(id)) {
                return slot;
            }
        }
        return null;
    }

    public @Nullable BlockSlot blockSlot(final Identifier hotId) {
        return blocks.get(hotId);
    }

    public @Nullable ItemSlot itemSlot(final Identifier hotId) {
        return items.get(hotId);
    }

    public @Nullable FluidSlot fluidSlot(final Identifier hotId) {
        return fluids.get(hotId);
    }

    public @Nullable EffectSlot effectSlot(final Identifier hotId) {
        return effects.get(hotId);
    }

    public Map<Identifier, BlockSlot> boundBlocks() {
        return Collections.unmodifiableMap(blocks);
    }

    public Map<Identifier, ItemSlot> boundItems() {
        return Collections.unmodifiableMap(items);
    }

    public Map<Identifier, FluidSlot> boundFluids() {
        return Collections.unmodifiableMap(fluids);
    }

    public @Nullable Identifier resolveId(final @Nullable String raw) {
        if (raw == null) {
            return null;
        }
        final Identifier id = Identifier.tryParse(raw.trim());
        if (id == null) {
            return null;
        }
        final BlockSlot block = blocks.get(id);
        if (block != null) {
            return block.id();
        }
        final ItemSlot item = items.get(id);
        if (item != null) {
            return item.id();
        }
        final FluidSlot fluid = fluids.get(id);
        if (fluid != null) {
            return fluid.id();
        }
        final FluidSlot bucket = buckets.get(id);
        if (bucket != null) {
            return bucket.bucket().id();
        }
        final EffectSlot effect = effects.get(id);
        if (effect != null) {
            return effect.id();
        }
        return id;
    }

    public @Nullable Identifier resolveEffectId(final @Nullable String raw) {
        if (raw == null) {
            return null;
        }
        final Identifier id = Identifier.tryParse(raw.trim());
        if (id == null) {
            return null;
        }
        final EffectSlot effect = effects.get(id);
        return effect != null ? effect.id() : id;
    }

    public String rewrite(final String value) {
        final Identifier id = Identifier.tryParse(value);
        if (id == null) {
            return value;
        }
        final Identifier resolved = resolveId(value);
        return resolved == null || resolved.equals(id) ? value : resolved.toString();
    }

    private String lootTablePattern(final String pattern) {
        if (pattern == null || pattern.endsWith("*")) {
            return pattern;
        }
        final Identifier id = Identifier.tryParse(pattern);
        if (id != null && blocks.containsKey(id)) {
            return id.getNamespace() + ":blocks/" + id.getPath();
        }
        return pattern;
    }

    public void refreshItem(final ItemSlot slot) {
        if (!slot.isBound()) {
            slot.components().clearOverrides();
            return;
        }
        final Identifier hot = slot.hotId();
        final ItemSpec spec = slot.spec();
        final boolean blockItem = "block_item".equals(slot.pool());
        final String key = (blockItem ? "block." : "item.") + hot.getNamespace() + "." + hot.getPath();
        final String fallback = spec.name != null ? spec.name : BlockLogic.titleCase(hot.getPath());
        try {
            final ItemComponents.Result result = ItemComponents.build(spec, key, fallback, provider(), this::resolveId);
            slot.components().setOverrides(result.components(), result.managed());
        } catch (final RuntimeException e) {
            LOGGER.error("Could not build item components for {}", hot, e);
        }
    }

    public void refreshAllItems() {
        for (final ItemSlot slot : itemSlotList()) {
            if (slot.isBound()) {
                refreshItem(slot);
            }
        }
        ensureComponentBindings();
    }

    private List<ItemSlot> itemSlotList() {
        List<ItemSlot> list = allItemSlots;
        if (list == null) {
            list = ContentRegistration.allItemSlots();
            allItemSlots = list;
        }
        return list;
    }

    public void ensureComponentBindings() {
        for (final ItemSlot slot : itemSlotList()) {
            final Item item = slot.item();
            if (item == null) {
                continue;
            }
            @SuppressWarnings("deprecation")
            final Holder.Reference<Item> holder = item.builtInRegistryHolder();
            if (!holder.areComponentsBound()) {
                continue;
            }
            final DataComponentMap current = holder.components();
            if (current != slot.components()) {
                slot.components().setBase(current);
                holder.bindComponents(slot.components());
            }
        }
    }

    public String describeSlots() {
        final StringBuilder out = new StringBuilder();
        for (final BlockKind kind : BlockKind.values()) {
            final List<BlockSlot> pool = ContentRegistration.blockSlots(kind);
            out.append(kind.id()).append(' ').append(pool.stream().filter(ContentSlot::isBound).count())
                    .append('/').append(pool.size()).append(", ");
        }
        out.append("item ").append(ContentRegistration.itemSlots().stream().filter(ContentSlot::isBound).count())
                .append('/').append(ContentRegistration.itemSlots().size());
        out.append(", fluid ").append(ContentRegistration.fluidSlots().stream().filter(ContentSlot::isBound).count())
                .append('/').append(ContentRegistration.fluidSlots().size());
        out.append(", effect ").append(ContentRegistration.effectSlots().stream().filter(ContentSlot::isBound).count())
                .append('/').append(ContentRegistration.effectSlots().size());
        return out.toString();
    }
}
