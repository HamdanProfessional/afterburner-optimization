package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.AbstractMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.cauldron.CauldronInteractions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class LegacyCauldronMap {
    private static final LegacyCauldronMap EMPTY = new LegacyCauldronMap("empty", CauldronInteractions.EMPTY);
    private static final LegacyCauldronMap WATER = new LegacyCauldronMap("water", CauldronInteractions.WATER);
    private static final LegacyCauldronMap LAVA = new LegacyCauldronMap("lava", CauldronInteractions.LAVA);
    private static final LegacyCauldronMap POWDER_SNOW =
            new LegacyCauldronMap("powder_snow", CauldronInteractions.POWDER_SNOW);

    private final String name;
    private final CauldronInteraction.Dispatcher dispatcher;
    private final Map<Item, CauldronInteraction> map = new View();
    private final Map<Item, CauldronInteraction> added = new HashMap<>();

    private LegacyCauldronMap(final String name, final CauldronInteraction.Dispatcher dispatcher) {
        this.name = name;
        this.dispatcher = dispatcher;
    }

    public String name() {
        return name;
    }

    public Map<Item, CauldronInteraction> map() {
        return map;
    }

    public CauldronInteraction.Dispatcher dispatcher() {
        return dispatcher;
    }

    public static LegacyCauldronMap newInteractionMap(final String name) {
        return new LegacyCauldronMap(name, new CauldronInteraction.Dispatcher());
    }

    public static LegacyCauldronMap empty() {
        return EMPTY;
    }

    public static LegacyCauldronMap water() {
        return WATER;
    }

    public static LegacyCauldronMap lava() {
        return LAVA;
    }

    public static LegacyCauldronMap powderSnow() {
        return POWDER_SNOW;
    }

    public static CauldronInteraction dyedItem() {
        return Shared.DYED_ITEM;
    }

    public static CauldronInteraction banner() {
        return Shared.BANNER;
    }

    public static CauldronInteraction shulkerBox() {
        return Shared.SHULKER_BOX;
    }

    public static CauldronInteraction fillWater() {
        return Shared.FILL_WATER;
    }

    public static CauldronInteraction fillLava() {
        return Shared.FILL_LAVA;
    }

    public static CauldronInteraction fillPowderSnow() {
        return Shared.FILL_POWDER_SNOW;
    }

    private void putInDispatcher(final Item item, final CauldronInteraction interaction) {
        final MethodHandle put = Shared.PUT;
        if (put == null) {
            throw new IllegalStateException("can't reach CauldronInteraction.Dispatcher.put in this game");
        }
        try {
            put.invokeExact(dispatcher, item, interaction);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Shared {
        private static final MethodType INTERACT = MethodType.methodType(InteractionResult.class, BlockState.class,
                Level.class, BlockPos.class, Player.class, InteractionHand.class, ItemStack.class);
        private static final MethodHandle PUT = find(CauldronInteraction.Dispatcher.class, "put",
                MethodType.methodType(void.class, Item.class, CauldronInteraction.class), false);
        private static final CauldronInteraction DYED_ITEM = shared("dyedItemIteration");
        private static final CauldronInteraction BANNER = shared("bannerInteraction");
        private static final CauldronInteraction SHULKER_BOX = shared("shulkerBoxInteraction");
        private static final CauldronInteraction FILL_WATER = shared("fillWaterInteraction");
        private static final CauldronInteraction FILL_LAVA = shared("fillLavaInteraction");
        private static final CauldronInteraction FILL_POWDER_SNOW = shared("fillPowderSnowInteraction");

        private Shared() {
        }

        private static MethodHandle find(final Class<?> owner, final String name, final MethodType type,
                final boolean isStatic) {
            try {
                final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
                return isStatic ? lookup.findStatic(owner, name, type) : lookup.findVirtual(owner, name, type);
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }

        private static CauldronInteraction shared(final String name) {
            final MethodHandle handle = find(CauldronInteractions.class, name, INTERACT, true);
            if (handle == null) {
                return CauldronInteraction.DEFAULT;
            }
            return (state, level, pos, player, hand, stack) -> {
                try {
                    return (InteractionResult) handle.invokeExact(state, level, pos, player, hand, stack);
                } catch (final RuntimeException | Error e) {
                    throw e;
                } catch (final Throwable e) {
                    throw new IllegalStateException(e);
                }
            };
        }
    }

    private final class View extends AbstractMap<Item, CauldronInteraction> {
        @Override
        public CauldronInteraction put(final Item item, final CauldronInteraction interaction) {
            putInDispatcher(item, interaction);
            return added.put(item, interaction);
        }

        @Override
        public CauldronInteraction get(final Object key) {
            if (!(key instanceof Item item)) return CauldronInteraction.DEFAULT;
            final CauldronInteraction own = added.get(item);
            if (own != null) return own;
            return item.builtInRegistryHolder().areComponentsBound()
                    ? dispatcher.get(new ItemStack(item)) : CauldronInteraction.DEFAULT;
        }

        @Override
        public boolean containsKey(final Object key) {
            return get(key) != CauldronInteraction.DEFAULT;
        }

        @Override
        public CauldronInteraction remove(final Object key) {
            if (!(key instanceof Item item)) return null;
            putInDispatcher(item, CauldronInteraction.DEFAULT);
            return added.remove(item);
        }

        @Override
        public Set<Entry<Item, CauldronInteraction>> entrySet() {
            return added.entrySet();
        }
    }
}
