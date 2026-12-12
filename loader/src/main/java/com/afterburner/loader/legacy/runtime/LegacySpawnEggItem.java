package com.afterburner.loader.legacy.runtime;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.TypedEntityData;

public class LegacySpawnEggItem extends SpawnEggItem {
    private static final Map<EntityType<? extends Mob>, SpawnEggItem> BY_ID = new IdentityHashMap<>();

    public EntityType<?> defaultType;
    private final int backgroundColor;
    private final int highlightColor;

    public LegacySpawnEggItem(final EntityType<? extends Mob> type, final int background, final int highlight, final Item.Properties properties) {
        this(type, background, highlight, properties, new LateType());
    }

    private LegacySpawnEggItem(final EntityType<? extends Mob> type, final int background, final int highlight, final Item.Properties properties,
            final LateType late) {
        super(properties.delayedComponent(DataComponents.ENTITY_DATA, late));
        late.item = this;
        defaultType = type;
        backgroundColor = background;
        highlightColor = highlight;
        if (type != null) {
            synchronized (BY_ID) {
                BY_ID.put(type, this);
            }
        }
    }

    public static SpawnEggItem create(final EntityType<? extends Mob> type, final int background, final int highlight,
            final Item.Properties properties) {
        return new LegacySpawnEggItem(type, background, highlight, properties);
    }

    protected EntityType<?> getDefaultType() {
        return defaultType;
    }

    public int getColor(final int layer) {
        return layer == 0 ? backgroundColor : highlightColor;
    }

    public EntityType<?> legacy$getType(final ItemStack stack) {
        return superType(this, stack);
    }

    public static EntityType<?> typeOf(final SpawnEggItem item, final ItemStack stack) {
        return item instanceof LegacySpawnEggItem legacy ? legacy.legacy$getType(stack) : SpawnEggItem.getType(stack);
    }

    public static EntityType<?> superType(final SpawnEggItem item, final ItemStack stack) {
        final TypedEntityData<EntityType<?>> data = stack.get(DataComponents.ENTITY_DATA);
        if (data != null) {
            return data.type();
        }
        return item instanceof LegacySpawnEggItem legacy ? legacy.getDefaultType() : null;
    }

    public static int colorOf(final SpawnEggItem item, final int layer) {
        if (item instanceof LegacySpawnEggItem legacy) {
            return layer == 0 ? legacy.backgroundColor : legacy.highlightColor;
        }
        return -1;
    }

    public static Map<EntityType<? extends Mob>, SpawnEggItem> eggsById() {
        return BY_ID;
    }

    public static Iterable<SpawnEggItem> eggs() {
        synchronized (BY_ID) {
            return java.util.List.copyOf(BY_ID.values());
        }
    }

    public static SpawnEggItem eggById(final EntityType<?> type) {
        final SpawnEggItem legacy;
        synchronized (BY_ID) {
            legacy = BY_ID.get(type);
        }
        if (legacy != null) {
            return legacy;
        }
        return LegacyDeferredSpawnEggItem.deferredOnlyById(type);
    }

    private static final class LateType implements DataComponentInitializers.SingleComponentInitializer<TypedEntityData<EntityType<?>>> {
        LegacySpawnEggItem item;

        @Override
        public TypedEntityData<EntityType<?>> create(final HolderLookup.Provider lookup) {
            final EntityType<?> type = item == null ? null : item.getDefaultType();
            return type == null ? null : TypedEntityData.of(type, new CompoundTag());
        }
    }
}
