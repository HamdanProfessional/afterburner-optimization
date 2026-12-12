package com.afterburner.loader.forge;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.items.IItemHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraftforge.common.capabilities.CapabilityProvider;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jspecify.annotations.Nullable;

final class LiveCapabilities {
    private static final Field CAPABILITIES = Access.field(CapabilityProvider.class, "capabilities");
    private static final Field INITIALIZED = Access.field(CapabilityProvider.class, "initialized");
    private static final Field LAZY = Access.field(CapabilityProvider.class, "isLazy");
    private static final Field VALID = Access.field(CapabilityProvider.class, "valid");
    private static final Field CAPS = Access.field(CapabilityDispatcher.class, "caps");
    private static final Field WRITERS = Access.field(CapabilityDispatcher.class, "writers");
    private static final Field NAMES = Access.field(CapabilityDispatcher.class, "names");
    private static final Field LISTENERS = Access.field(CapabilityDispatcher.class, "listeners");

    private LiveCapabilities() {}

    static void attach(final ListenerCapture capture, final @Nullable MinecraftServer server, final List<String> warnings) {
        final List<ListenerCapture.Direct> levels = added(capture, AttachCapabilitiesEvent.Levels.BUS);
        final List<ListenerCapture.Direct> entities = added(capture, AttachCapabilitiesEvent.Entities.BUS);
        final List<ListenerCapture.Direct> blockEntities = added(capture, AttachCapabilitiesEvent.BlockEntities.BUS);
        final List<ListenerCapture.Direct> chunks = added(capture, AttachCapabilitiesEvent.LevelChunks.BUS);
        final List<ListenerCapture.Direct> stacks = added(capture, AttachCapabilitiesEvent.ItemStacks.BUS);
        if (levels.isEmpty() && entities.isEmpty() && blockEntities.isEmpty() && chunks.isEmpty() && stacks.isEmpty()) {
            return;
        }
        final List<Level> worlds = new ArrayList<>();
        if (server != null) {
            server.getAllLevels().forEach(worlds::add);
        }
        if (FMLEnvironment.dist.isClient() && LiveClient.clientLevel() != null) {
            worlds.add(LiveClient.clientLevel());
        }
        final int[] given = new int[1];
        final Set<String> failed = new HashSet<>();
        for (final Level level : worlds) {
            final Runnable work = () -> giveLevel(level, levels, entities, blockEntities, chunks, stacks, given, failed, warnings);
            if (level instanceof ServerLevel) {
                LiveForgeMods.onServerThread(server, work);
            } else {
                work.run();
            }
        }
        if (given[0] > 0) {
            LiveForgeMods.LOGGER.info("Gave {} existing levels, entities, block entities, chunks and item stacks the capabilities the new mods attach",
                    given[0]);
        }
    }

    private static void giveLevel(final Level level, final List<ListenerCapture.Direct> levels, final List<ListenerCapture.Direct> entities,
            final List<ListenerCapture.Direct> blockEntities, final List<ListenerCapture.Direct> chunks, final List<ListenerCapture.Direct> stacks,
            final int[] given, final Set<String> failed, final List<String> warnings) {
        if (!levels.isEmpty()) {
            give(levels, level, level, AttachCapabilitiesEvent.Levels::new, null, given, failed, warnings);
        }
        final Set<ItemStack> found = Collections.newSetFromMap(new IdentityHashMap<>());
        if (!entities.isEmpty() || !stacks.isEmpty()) {
            for (final Entity entity : entities(level)) {
                if (entity.isRemoved()) {
                    continue;
                }
                if (!entities.isEmpty()) {
                    give(entities, entity, entity, AttachCapabilitiesEvent.Entities::new, null, given, failed, warnings);
                }
                if (!stacks.isEmpty()) {
                    stacksOf(entity, found, failed);
                }
            }
        }
        if (!chunks.isEmpty() || !blockEntities.isEmpty() || !stacks.isEmpty()) {
            for (final LevelChunk chunk : chunks(level)) {
                if (!chunks.isEmpty()) {
                    final CapabilityProvider<?> provider = Access.get(chunk, LevelChunk.class, "capProvider");
                    give(chunks, chunk, provider, AttachCapabilitiesEvent.LevelChunks::new, null, given, failed, warnings);
                }
                if (!blockEntities.isEmpty() || !stacks.isEmpty()) {
                    for (final BlockEntity blockEntity : List.copyOf(chunk.getBlockEntities().values())) {
                        if (blockEntity.isRemoved()) {
                            continue;
                        }
                        if (!blockEntities.isEmpty()) {
                            give(blockEntities, blockEntity, blockEntity, AttachCapabilitiesEvent.BlockEntities::new, null, given, failed,
                                    warnings);
                        }
                        if (!stacks.isEmpty()) {
                            stacksOf(blockEntity, found, failed);
                        }
                    }
                }
            }
        }
        for (final ItemStack stack : found) {
            if (!stack.isEmpty()) {
                give(stacks, stack, stack, AttachCapabilitiesEvent.ItemStacks::new, held -> held.getItem().getCapabilityProvider(held), given,
                        failed, warnings);
            }
        }
    }

    private static List<ListenerCapture.Direct> added(final ListenerCapture capture, final EventBus<?> bus) {
        try {
            return ListenerCapture.direct(capture.added(bus));
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not read the listeners of {}", bus, e);
            return List.of();
        }
    }

    private static void stacksOf(final Entity entity, final Set<ItemStack> found, final Set<String> failed) {
        try {
            if (entity instanceof LivingEntity living) {
                for (final EquipmentSlot slot : EquipmentSlot.values()) {
                    found.add(living.getItemBySlot(slot));
                }
            }
            if (entity instanceof Player player) {
                addAll(player.getInventory(), found);
                addAll(player.getEnderChestInventory(), found);
                addAll(player.inventoryMenu, found);
                if (player.containerMenu != null) {
                    addAll(player.containerMenu, found);
                }
            }
            if (entity instanceof ItemEntity item) {
                found.add(item.getItem());
            }
            if (entity instanceof ItemFrame frame) {
                found.add(frame.getItem());
            }
            if (entity instanceof InventoryCarrier carrier) {
                addAll(carrier.getInventory(), found);
            }
            if (entity instanceof Container container) {
                addAll(container, found);
            }
            if (!(entity instanceof Player)) {
                entity.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handler -> addAll(handler, found));
            }
        } catch (final RuntimeException e) {
            if (failed.add("stacks of " + entity.getClass().getName())) {
                LiveForgeMods.LOGGER.debug("Could not list the item stacks of {}", entity, e);
            }
        }
    }

    private static void stacksOf(final BlockEntity blockEntity, final Set<ItemStack> found, final Set<String> failed) {
        try {
            if (blockEntity instanceof Container container) {
                addAll(container, found);
            }
            if (blockEntity instanceof CampfireBlockEntity campfire) {
                found.addAll(campfire.getItems());
            }
            if (blockEntity instanceof LecternBlockEntity lectern) {
                found.add(lectern.getBook());
            }
            if (blockEntity instanceof BrushableBlockEntity brushable) {
                found.add(brushable.getItem());
            }
            blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handler -> addAll(handler, found));
        } catch (final RuntimeException e) {
            if (failed.add("stacks of " + blockEntity.getClass().getName())) {
                LiveForgeMods.LOGGER.debug("Could not list the item stacks of {}", blockEntity, e);
            }
        }
    }

    private static void addAll(final Container container, final Set<ItemStack> found) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            found.add(container.getItem(i));
        }
    }

    private static void addAll(final IItemHandler handler, final Set<ItemStack> found) {
        for (int i = 0; i < handler.getSlots(); i++) {
            found.add(handler.getStackInSlot(i));
        }
    }

    private static void addAll(final AbstractContainerMenu menu, final Set<ItemStack> found) {
        for (final Slot slot : List.copyOf(menu.slots)) {
            found.add(slot.getItem());
        }
        found.add(menu.getCarried());
    }

    @SuppressWarnings("unchecked")
    private static <T> void give(final List<ListenerCapture.Direct> listeners, final T object, final CapabilityProvider<?> provider,
            final Function<T, ? extends AttachCapabilitiesEvent> newEvent, final @Nullable Function<T, ICapabilityProvider> parent,
            final int[] given, final Set<String> failed, final List<String> warnings) {
        if (Access.getBoolean(LAZY, provider) && !Access.getBoolean(INITIALIZED, provider)) {
            return;
        }
        if (!Access.getBoolean(VALID, provider)) {
            return;
        }
        final AttachCapabilitiesEvent event;
        try {
            event = newEvent.apply(object);
            ListenerCapture.invokeDirectly(listeners, event);
        } catch (final Throwable t) {
            final String kind = object.getClass().getSimpleName();
            if (failed.add(kind)) {
                LiveForgeMods.LOGGER.warn("Attaching the new mods' capabilities to an existing {} failed", kind, t);
                warnings.add("Attaching its capabilities to existing " + kind + " objects failed: " + LiveModLoad.rootMessage(t));
            }
            return;
        }
        if (event.getCapabilities().isEmpty()) {
            return;
        }
        final CapabilityDispatcher added = new CapabilityDispatcher(event.getCapabilities(), new ArrayList<>(event.getListeners()));
        final CapabilityDispatcher old = Access.get(CAPABILITIES, provider);
        if (old == null) {
            final ICapabilityProvider parentProvider = parent == null ? null : parent.apply(object);
            Access.set(CAPABILITIES, provider, parentProvider == null ? added
                    : new CapabilityDispatcher(event.getCapabilities(), new ArrayList<>(event.getListeners()), parentProvider));
        } else {
            if (!java.util.Collections.disjoint(Arrays.asList((String[]) Access.get(NAMES, old)), Arrays.asList((String[]) Access.get(NAMES, added)))) {
                return;
            }
            final CapabilityDispatcher merged = new CapabilityDispatcher(Map.of(), new ArrayList<>());
            Access.set(CAPS, merged, concat(Access.get(CAPS, old), Access.get(CAPS, added)));
            Access.set(WRITERS, merged, concat(Access.get(WRITERS, old), Access.get(WRITERS, added)));
            Access.set(NAMES, merged, concat(Access.get(NAMES, old), Access.get(NAMES, added)));
            final List<Runnable> invalidators = new ArrayList<>((List<Runnable>) Access.get(LISTENERS, old));
            invalidators.addAll(Access.get(LISTENERS, added));
            Access.set(LISTENERS, merged, invalidators);
            Access.set(CAPABILITIES, provider, merged);
        }
        given[0]++;
    }

    private static Object concat(final Object first, final Object second) {
        final int a = Array.getLength(first);
        final int b = Array.getLength(second);
        final Object joined = Array.newInstance(first.getClass().getComponentType(), a + b);
        System.arraycopy(first, 0, joined, 0, a);
        System.arraycopy(second, 0, joined, a, b);
        return joined;
    }

    private static List<Entity> entities(final Level level) {
        final List<Entity> entities = new ArrayList<>();
        if (level instanceof ServerLevel server) {
            server.getAllEntities().forEach(entities::add);
        } else if (FMLEnvironment.dist.isClient()) {
            entities.addAll(LiveClient.clientEntities(level));
        }
        return entities;
    }

    private static List<LevelChunk> chunks(final Level level) {
        final List<LevelChunk> chunks = new ArrayList<>();
        try {
            if (level instanceof ServerLevel server) {
                final ChunkMap map = server.getChunkSource().chunkMap;
                final Map<Long, ChunkHolder> holders = Access.get(map, ChunkMap.class, "visibleChunkMap");
                for (final ChunkHolder holder : List.copyOf(holders.values())) {
                    final var result = holder.getFullChunkFuture().getNow(null);
                    final LevelChunk chunk = result == null ? null : result.orElse(null);
                    if (chunk != null) {
                        chunks.add(chunk);
                    }
                }
            } else if (FMLEnvironment.dist.isClient()) {
                chunks.addAll(LiveClient.clientChunks(level));
            }
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not list the loaded chunks of {}", level.dimension().identifier(), e);
        }
        return chunks;
    }
}
