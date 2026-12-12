package com.afterburner.loader.forge;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.ClassTreeIdRegistry;
import net.minecraft.world.entity.Entity;

public final class LiveEntityData {
    private static final int MAX_ID = 254;
    private static final Set<Class<?>> SPREAD = ConcurrentHashMap.newKeySet();
    private static volatile boolean anySpread;

    private LiveEntityData() {}

    public static <T> EntityDataAccessor<T> defineId(final Class<? extends SyncedDataHolder> owner, final EntityDataSerializer<T> serializer) {
        final int id;
        synchronized (LiveEntityData.class) {
            id = allocate(owner);
        }
        if (id > MAX_ID) {
            throw new IllegalArgumentException("Data value id is too big with " + id + "! (Max is " + MAX_ID + ")");
        }
        return serializer.createAccessor(id);
    }

    private static int allocate(final Class<?> owner) {
        final ClassTreeIdRegistry registry = Reflection.registry();
        final Object2IntMap<Class<?>> lastIds = Reflection.lastIds(registry);
        final List<Class<?>> below = new ArrayList<>();
        int last = registry.getLastIdFor(owner);
        for (final Object2IntMap.Entry<Class<?>> entry : lastIds.object2IntEntrySet()) {
            final Class<?> type = entry.getKey();
            if (type != owner && owner.isAssignableFrom(type)) {
                below.add(type);
                last = Math.max(last, entry.getIntValue());
            }
        }
        if (below.isEmpty()) {
            return registry.define(owner);
        }
        final int id = last + 1;
        lastIds.put(owner, id);
        for (final Class<?> type : below) {
            lastIds.put(type, id);
        }
        SPREAD.add(owner);
        anySpread = true;
        LiveForgeMods.LOGGER.info("New synched data of {} takes id {}, after the ids its {} subclass(es) already use", owner.getName(), id,
                below.size());
        return id;
    }

    public static void fillGaps(final SyncedDataHolder holder, final SynchedEntityData.DataItem<?>[] items) {
        if (!anySpread || !spread(holder.getClass())) {
            return;
        }
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null) {
                items[i] = placeholder(i);
            }
        }
    }

    private static boolean spread(final Class<?> type) {
        for (final Class<?> owner : SPREAD) {
            if (owner.isAssignableFrom(type)) {
                return true;
            }
        }
        return false;
    }

    public static SynchedEntityData.DataItem<?>[] grow(final SyncedDataHolder holder, final SynchedEntityData.DataItem<?>[] items) {
        final int count = Reflection.registry().getCount(holder.getClass());
        if (count <= items.length || !(holder instanceof Entity entity)) {
            return items;
        }
        SynchedEntityData.DataItem<?>[] defined = new SynchedEntityData.DataItem<?>[0];
        try {
            final SynchedEntityData.Builder builder = new SynchedEntityData.Builder(holder);
            Reflection.DEFINE.invoke(entity, builder);
            defined = Reflection.builderItems(builder);
        } catch (final InvocationTargetException e) {
            LiveForgeMods.LOGGER.warn("Could not read the default synched data of {}; its new values stay empty", entity, e.getCause());
        } catch (final ReflectiveOperationException | RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not read the default synched data of {}; its new values stay empty", entity, e);
        }
        final SynchedEntityData.DataItem<?>[] grown = Arrays.copyOf(items, count);
        for (int i = items.length; i < count; i++) {
            grown[i] = i < defined.length && defined[i] != null ? defined[i] : placeholder(i);
        }
        return grown;
    }

    private static SynchedEntityData.DataItem<Byte> placeholder(final int id) {
        return new SynchedEntityData.DataItem<>(EntityDataSerializers.BYTE.createAccessor(id), (byte) 0);
    }

    private static final class Reflection {
        private static final Field ID_REGISTRY = Access.field(SynchedEntityData.class, "ID_REGISTRY");
        private static final Field LAST_IDS = Access.field(ClassTreeIdRegistry.class, "classToLastIdCache");
        private static final Field BUILDER_ITEMS = Access.field(SynchedEntityData.Builder.class, "itemsById");
        static final Method DEFINE = Access.method(Entity.class, "defineSynchedData", SynchedEntityData.Builder.class);

        static ClassTreeIdRegistry registry() {
            return Access.get(ID_REGISTRY, null);
        }

        static Object2IntMap<Class<?>> lastIds(final ClassTreeIdRegistry registry) {
            return Access.get(LAST_IDS, registry);
        }

        static SynchedEntityData.DataItem<?>[] builderItems(final SynchedEntityData.Builder builder) {
            return Access.get(BUILDER_ITEMS, builder);
        }
    }
}
