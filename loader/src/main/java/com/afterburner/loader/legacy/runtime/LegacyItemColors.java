package com.afterburner.loader.legacy.runtime;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public final class LegacyItemColors {
    private static final Map<Item, Entry> COLORS = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    public LegacyItemColors() {
    }

    public void register(final LegacyItemColor color, final ItemLike... items) {
        if (color == null) {
            return;
        }
        final String modId = LegacyEvents.activeModId();
        final Entry entry = new Entry(color, modId);
        for (final ItemLike item : items) {
            if (item != null) {
                COLORS.put(item.asItem(), entry);
            }
        }
    }

    public int getColor(final ItemStack stack, final int tintIndex) {
        return color(stack, tintIndex);
    }

    public static LegacyItemColors createDefault(final BlockColors blockColors) {
        return new LegacyItemColors();
    }

    static int color(final ItemStack stack, final int tintIndex) {
        if (stack == null || stack.isEmpty()) {
            return -1;
        }
        final Entry entry = COLORS.get(stack.getItem());
        if (entry == null) {
            return -1;
        }
        try {
            return entry.color().getColor(stack, tintIndex);
        } catch (final VirtualMachineError error) {
            throw error;
        } catch (final Throwable failure) {
            warnOnce(entry.modId(), entry.color().getClass().getName(), failure);
            return -1;
        }
    }

    private static void warnOnce(final String modId, final String what, final Throwable failure) {
        final String key = modId == null || modId.isEmpty() ? what : modId;
        if (WARNED.add(key)) {
            LegacyEvents.LOGGER.warn("{}: item colour callback {} threw; it returns -1 (untinted) from now on: {}", key, what,
                    failure.toString());
        }
    }

    private record Entry(LegacyItemColor color, String modId) {
    }
}
