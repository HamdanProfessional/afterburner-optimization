package com.afterburner.loader.legacy.runtime;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Item;

public class LegacyBoatItem extends BoatItem {
    private static final ClassValue<Field> TYPE_FIELD = new ClassValue<>() {
        @Override
        protected Field computeValue(final Class<?> type) {
            for (Class<?> c = type; c != null && c != LegacyBoatItem.class; c = c.getSuperclass()) {
                for (final Field field : c.getDeclaredFields()) {
                    if (field.getType() == EntityType.class && !Modifier.isStatic(field.getModifiers())) {
                        try {
                            field.setAccessible(true);
                            return field;
                        } catch (final RuntimeException e) {
                            LegacyEvents.LOGGER.debug("Can't read the boat type of {}", type.getName(), e);
                            return null;
                        }
                    }
                }
            }
            return null;
        }
    };

    public LegacyBoatItem(final boolean hasChest, final LegacyBoatType type, final Item.Properties properties) {
        super(type.entityType(hasChest), properties);
    }

    @SuppressWarnings("unchecked")
    public EntityType<? extends AbstractBoat> legacyEntityType() {
        final Field field = TYPE_FIELD.get(getClass());
        if (field == null) {
            return null;
        }
        try {
            return (EntityType<? extends AbstractBoat>) field.get(this);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
