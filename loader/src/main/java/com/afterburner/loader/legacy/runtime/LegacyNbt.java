package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

public final class LegacyNbt {
    private static final byte[] NO_BYTES = new byte[0];
    private static final int[] NO_INTS = new int[0];
    private static final long[] NO_LONGS = new long[0];

    private LegacyNbt() {
    }

    public static byte getByte(final CompoundTag tag, final String key) {
        return tag.getByteOr(key, (byte) 0);
    }

    public static short getShort(final CompoundTag tag, final String key) {
        return tag.getShortOr(key, (short) 0);
    }

    public static int getInt(final CompoundTag tag, final String key) {
        return tag.getIntOr(key, 0);
    }

    public static long getLong(final CompoundTag tag, final String key) {
        return tag.getLongOr(key, 0L);
    }

    public static float getFloat(final CompoundTag tag, final String key) {
        return tag.getFloatOr(key, 0f);
    }

    public static double getDouble(final CompoundTag tag, final String key) {
        return tag.getDoubleOr(key, 0d);
    }

    public static String getString(final CompoundTag tag, final String key) {
        return tag.getStringOr(key, "");
    }

    public static boolean getBoolean(final CompoundTag tag, final String key) {
        return tag.getBooleanOr(key, false);
    }

    public static byte[] getByteArray(final CompoundTag tag, final String key) {
        return tag.getByteArray(key).orElse(NO_BYTES);
    }

    public static int[] getIntArray(final CompoundTag tag, final String key) {
        return tag.getIntArray(key).orElse(NO_INTS);
    }

    public static long[] getLongArray(final CompoundTag tag, final String key) {
        return tag.getLongArray(key).orElse(NO_LONGS);
    }

    public static CompoundTag getCompound(final CompoundTag tag, final String key) {
        return tag.getCompoundOrEmpty(key);
    }

    public static ListTag getList(final CompoundTag tag, final String key, final int type) {
        final ListTag list = tag.getListOrEmpty(key);
        for (final Tag element : list) {
            if (element.getId() != type) {
                return new ListTag();
            }
        }
        return list;
    }

    public static boolean contains(final CompoundTag tag, final String key, final int type) {
        final Tag value = tag.get(key);
        if (value == null) {
            return false;
        }
        return type == 99 ? value instanceof NumericTag : value.getId() == type;
    }

    public static byte getTagType(final CompoundTag tag, final String key) {
        final Tag value = tag.get(key);
        return value == null ? 0 : value.getId();
    }

    public static Set<String> getAllKeys(final CompoundTag tag) {
        return tag.keySet();
    }

    public static UUID getUUID(final CompoundTag tag, final String key) {
        final Tag value = tag.get(key);
        if (value instanceof IntArrayTag ints && ints.getAsIntArray().length == 4) {
            return UUIDUtil.uuidFromIntArray(ints.getAsIntArray());
        }
        throw new IllegalArgumentException("Expected UUID-Tag to be of type IntArrayTag, but found " + value);
    }

    public static boolean hasUUID(final CompoundTag tag, final String key) {
        return tag.get(key) instanceof IntArrayTag ints && ints.getAsIntArray().length == 4;
    }

    public static void putUUID(final CompoundTag tag, final String key, final UUID uuid) {
        tag.put(key, new IntArrayTag(UUIDUtil.uuidToIntArray(uuid)));
    }

    public static CompoundTag getCompound(final ListTag list, final int index) {
        return list.getCompoundOrEmpty(index);
    }

    public static ListTag getList(final ListTag list, final int index) {
        return list.getListOrEmpty(index);
    }

    public static short getShort(final ListTag list, final int index) {
        return list.getShortOr(index, (short) 0);
    }

    public static int getInt(final ListTag list, final int index) {
        return list.getIntOr(index, 0);
    }

    public static int[] getIntArray(final ListTag list, final int index) {
        return list.getIntArray(index).orElse(NO_INTS);
    }

    public static long[] getLongArray(final ListTag list, final int index) {
        return list.getLongArray(index).orElse(NO_LONGS);
    }

    public static double getDouble(final ListTag list, final int index) {
        return list.getDoubleOr(index, 0d);
    }

    public static float getFloat(final ListTag list, final int index) {
        return list.getFloatOr(index, 0f);
    }

    public static String getString(final ListTag list, final int index) {
        return list.getStringOr(index, "");
    }

    public static String getAsString(final Tag tag) {
        return tag.asString().orElseGet(tag::toString);
    }
}
