package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class LegacyChestBoat extends ChestBoat {
    public LegacyChestBoat(final EntityType<? extends ChestBoat> type, final Level level) {
        this(type, level, new LegacyBoat.LateItem(Items.OAK_CHEST_BOAT));
    }

    private LegacyChestBoat(final EntityType<? extends ChestBoat> type, final Level level, final LegacyBoat.LateItem drop) {
        super(type, level, drop);
        drop.source = this::legacy$getDropItem;
    }

    public Item legacy$getDropItem() {
        return Items.OAK_CHEST_BOAT;
    }

    public LegacyBoatType getVariant() {
        return LegacyBoatType.OAK;
    }

    public void setVariant(final LegacyBoatType type) {
    }
}
