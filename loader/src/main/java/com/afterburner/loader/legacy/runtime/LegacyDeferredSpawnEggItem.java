package com.afterburner.loader.legacy.runtime;

import java.util.function.Supplier;

import net.minecraft.core.Holder;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

public class LegacyDeferredSpawnEggItem extends LegacySpawnEggItem {
    private final Supplier<? extends EntityType<? extends Mob>> typeSupplier;

    public LegacyDeferredSpawnEggItem(final Supplier<? extends EntityType<? extends Mob>> type, final int background,
            final int highlight, final Item.Properties properties) {
        super(null, background, highlight, properties);
        typeSupplier = type;
    }

    protected DispenseItemBehavior createDispenseBehavior() {
        return null;
    }

    public static SpawnEggItem deferredOnlyById(final EntityType<?> type) {
        return SpawnEggItem.byId(type).map(Holder::value).filter(SpawnEggItem.class::isInstance)
                .map(SpawnEggItem.class::cast).orElse(null);
    }

    public static SpawnEggItem fromEntityType(final EntityType<?> type) {
        return deferredOnlyById(type);
    }

    @Override
    protected EntityType<?> getDefaultType() {
        return typeSupplier == null ? null : typeSupplier.get();
    }
}
