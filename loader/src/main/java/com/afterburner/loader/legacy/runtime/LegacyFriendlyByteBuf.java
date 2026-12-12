package com.afterburner.loader.legacy.runtime;

import io.netty.handler.codec.DecoderException;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.security.PublicKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.codec.StreamEncoder;
import net.minecraft.util.Crypt;
import net.minecraft.util.CryptException;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class LegacyFriendlyByteBuf {
    private static final int MAX_PUBLIC_KEY_LENGTH = 512;

    private LegacyFriendlyByteBuf() {}

    public static <K, V> void writeMap(final FriendlyByteBuf buf, final Map<K, V> map, final StreamEncoder<? super FriendlyByteBuf, K> keys,
            final StreamEncoder<? super FriendlyByteBuf, V> values) {
        buf.writeVarInt(map.size());
        map.forEach((key, value) -> {
            keys.encode(buf, key);
            values.encode(buf, value);
        });
    }

    public static <K, V, M extends Map<K, V>> M readMap(final FriendlyByteBuf buf, final IntFunction<M> factory,
            final StreamDecoder<? super FriendlyByteBuf, K> keys, final StreamDecoder<? super FriendlyByteBuf, V> values) {
        final int size = buf.readVarInt();
        final M map = factory.apply(size);
        for (int i = 0; i < size; i++) {
            final K key = keys.decode(buf);
            map.put(key, values.decode(buf));
        }
        return map;
    }

    public static <K, V> Map<K, V> readMap(final FriendlyByteBuf buf, final StreamDecoder<? super FriendlyByteBuf, K> keys,
            final StreamDecoder<? super FriendlyByteBuf, V> values) {
        return readMap(buf, HashMap::newHashMap, keys, values);
    }

    public static <T> void writeCollection(final FriendlyByteBuf buf, final Collection<T> collection,
            final StreamEncoder<? super FriendlyByteBuf, T> elements) {
        buf.writeVarInt(collection.size());
        for (final T element : collection) {
            elements.encode(buf, element);
        }
    }

    public static <T, C extends Collection<T>> C readCollection(final FriendlyByteBuf buf, final IntFunction<C> factory,
            final StreamDecoder<? super FriendlyByteBuf, T> elements) {
        final int size = buf.readVarInt();
        final C collection = factory.apply(size);
        for (int i = 0; i < size; i++) {
            collection.add(elements.decode(buf));
        }
        return collection;
    }

    public static <T> List<T> readList(final FriendlyByteBuf buf, final StreamDecoder<? super FriendlyByteBuf, T> elements) {
        return readCollection(buf, ArrayList::new, elements);
    }

    public static <T> IntFunction<T> limitValue(final IntFunction<T> factory, final int limit) {
        return size -> {
            if (size > limit) {
                throw new DecoderException("Value " + size + " is larger than limit " + limit);
            }
            return factory.apply(size);
        };
    }

    public static void writeIntIdList(final FriendlyByteBuf buf, final IntList ids) {
        buf.writeVarInt(ids.size());
        ids.forEach(buf::writeVarInt);
    }

    public static IntList readIntIdList(final FriendlyByteBuf buf) {
        final int size = buf.readVarInt();
        final IntList ids = new IntArrayList(size);
        for (int i = 0; i < size; i++) {
            ids.add(buf.readVarInt());
        }
        return ids;
    }

    public static long[] readLongArray(final FriendlyByteBuf buf, final long[] into, final int maxLength) {
        final int size = buf.readVarInt();
        long[] array = into;
        if (array == null || array.length != size) {
            if (size > maxLength) {
                throw new DecoderException("LongArray with size " + size + " is bigger than allowed " + maxLength);
            }
            array = new long[size];
        }
        for (int i = 0; i < array.length; i++) {
            array[i] = buf.readLong();
        }
        return array;
    }

    public static void writeBlockHitResult(final FriendlyByteBuf buf, final BlockHitResult hit) {
        BlockHitResult.STREAM_CODEC.encode(buf, hit);
    }

    public static BlockHitResult readBlockHitResult(final FriendlyByteBuf buf) {
        return BlockHitResult.STREAM_CODEC.decode(buf);
    }

    public static void writeVec3(final FriendlyByteBuf buf, final Vec3 vec) {
        Vec3.STREAM_CODEC.encode(buf, vec);
    }

    public static Vec3 readVec3(final FriendlyByteBuf buf) {
        return Vec3.STREAM_CODEC.decode(buf);
    }

    public static FriendlyByteBuf writeSectionPos(final FriendlyByteBuf buf, final SectionPos pos) {
        buf.writeLong(pos.asLong());
        return buf;
    }

    public static SectionPos readSectionPos(final FriendlyByteBuf buf) {
        return SectionPos.of(buf.readLong());
    }

    public static FriendlyByteBuf writeDate(final FriendlyByteBuf buf, final Date date) {
        buf.writeLong(date.getTime());
        return buf;
    }

    public static Date readDate(final FriendlyByteBuf buf) {
        return new Date(buf.readLong());
    }

    public static void writeInstant(final FriendlyByteBuf buf, final Instant instant) {
        buf.writeLong(instant.toEpochMilli());
    }

    public static Instant readInstant(final FriendlyByteBuf buf) {
        return Instant.ofEpochMilli(buf.readLong());
    }

    public static FriendlyByteBuf writePublicKey(final FriendlyByteBuf buf, final PublicKey key) {
        buf.writeByteArray(key.getEncoded());
        return buf;
    }

    public static PublicKey readPublicKey(final FriendlyByteBuf buf) {
        try {
            return Crypt.byteToPublicKey(buf.readByteArray(MAX_PUBLIC_KEY_LENGTH));
        } catch (final CryptException e) {
            throw new DecoderException("Malformed public key bytes", e);
        }
    }
}
