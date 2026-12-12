package com.afterburner.loader.legacy.runtime;

import java.util.function.Supplier;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class LegacyBoat extends Boat {
    public LegacyBoat(final EntityType<? extends Boat> type, final Level level) {
        this(type, level, new LateItem(Items.OAK_BOAT));
    }

    private LegacyBoat(final EntityType<? extends Boat> type, final Level level, final LateItem drop) {
        super(type, level, drop);
        drop.source = this::legacy$getDropItem;
    }

    public Item legacy$getDropItem() {
        return Items.OAK_BOAT;
    }

    public LegacyBoatType getVariant() {
        return LegacyBoatType.OAK;
    }

    public void setVariant(final LegacyBoatType type) {
    }

    static final class LateItem implements Supplier<Item> {
        private final Item fallback;
        Supplier<Item> source;

        LateItem(final Item fallback) {
            this.fallback = fallback;
        }

        @Override
        public Item get() {
            final Supplier<Item> boat = source;
            final Item item = boat == null ? null : boat.get();
            return item == null ? fallback : item;
        }
    }
}
