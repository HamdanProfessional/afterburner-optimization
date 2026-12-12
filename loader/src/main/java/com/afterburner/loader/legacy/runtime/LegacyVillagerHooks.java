package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandles;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.biome.Biome;

public final class LegacyVillagerHooks {
    private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner legacy villagers");

    private LegacyVillagerHooks() {
    }

    private static VillagerType type(final String name) {
        return BuiltInRegistries.VILLAGER_TYPE.getValue(ResourceKey.create(Registries.VILLAGER_TYPE, Identifier.withDefaultNamespace(name)));
    }

    public static VillagerType desert() {
        return type("desert");
    }

    public static VillagerType jungle() {
        return type("jungle");
    }

    public static VillagerType plains() {
        return type("plains");
    }

    public static VillagerType savanna() {
        return type("savanna");
    }

    public static VillagerType snow() {
        return type("snow");
    }

    public static VillagerType swamp() {
        return type("swamp");
    }

    public static VillagerType taiga() {
        return type("taiga");
    }

    public static VillagerType newType(final String name) {
        return new VillagerType();
    }

    public static VillagerType byBiome(final Holder<Biome> biome) {
        return BuiltInRegistries.VILLAGER_TYPE.getValue(VillagerType.byBiome(biome));
    }

    public static VillagerData newData(final VillagerType type, final VillagerProfession profession, final int level) {
        return new VillagerData(BuiltInRegistries.VILLAGER_TYPE.wrapAsHolder(type),
                BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(profession), level);
    }

    public static VillagerType getType(final VillagerData data) {
        return data.type().value();
    }

    public static VillagerData setType(final VillagerData data, final VillagerType type) {
        return data.withType(BuiltInRegistries.VILLAGER_TYPE.wrapAsHolder(type));
    }

    public static VillagerData setProfession(final VillagerData data, final VillagerProfession profession) {
        return data.withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(profession));
    }

    public static Map<ResourceKey<Biome>, VillagerType> typesByBiome() {
        return ByBiome.INSTANCE;
    }

    private static final class ByBiome extends AbstractMap<ResourceKey<Biome>, VillagerType> {
        static final ByBiome INSTANCE = new ByBiome(backing());

        private final Map<ResourceKey<Biome>, ResourceKey<VillagerType>> keys;

        private ByBiome(final Map<ResourceKey<Biome>, ResourceKey<VillagerType>> keys) {
            this.keys = keys;
        }

        @SuppressWarnings("unchecked")
        private static Map<ResourceKey<Biome>, ResourceKey<VillagerType>> backing() {
            try {
                return (Map<ResourceKey<Biome>, ResourceKey<VillagerType>>) MethodHandles
                        .privateLookupIn(VillagerType.class, MethodHandles.lookup())
                        .findStaticGetter(VillagerType.class, "BY_BIOME", Map.class).invoke();
            } catch (final Throwable e) {
                LOGGER.warn("26.3's villager biome table can't be reached; 1.21 mod biome villager types are left out", e);
                return new HashMap<>();
            }
        }

        private static VillagerType value(final ResourceKey<VillagerType> key) {
            return key == null ? null : BuiltInRegistries.VILLAGER_TYPE.getValue(key);
        }

        @Override
        public VillagerType get(final Object biome) {
            return value(this.keys.get(biome));
        }

        @Override
        public boolean containsKey(final Object biome) {
            return this.keys.containsKey(biome);
        }

        @Override
        public VillagerType put(final ResourceKey<Biome> biome, final VillagerType type) {
            final ResourceKey<VillagerType> key = BuiltInRegistries.VILLAGER_TYPE.getResourceKey(type).orElse(null);
            if (key == null) {
                LOGGER.warn("A 1.21 mod gave biome {} an unregistered villager type; left out", biome);
                return get(biome);
            }
            synchronized (this.keys) {
                return value(this.keys.put(biome, key));
            }
        }

        @Override
        public VillagerType remove(final Object biome) {
            synchronized (this.keys) {
                return value(this.keys.remove(biome));
            }
        }

        @Override
        public int size() {
            return this.keys.size();
        }

        @Override
        public Set<Entry<ResourceKey<Biome>, VillagerType>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<ResourceKey<Biome>, VillagerType>> iterator() {
                    final Iterator<Entry<ResourceKey<Biome>, ResourceKey<VillagerType>>> entries = ByBiome.this.keys.entrySet().iterator();
                    return new Iterator<>() {
                        @Override
                        public boolean hasNext() {
                            return entries.hasNext();
                        }

                        @Override
                        public Entry<ResourceKey<Biome>, VillagerType> next() {
                            final Entry<ResourceKey<Biome>, ResourceKey<VillagerType>> entry = entries.next();
                            return new SimpleImmutableEntry<>(entry.getKey(), value(entry.getValue()));
                        }

                        @Override
                        public void remove() {
                            entries.remove();
                        }
                    };
                }

                @Override
                public int size() {
                    return ByBiome.this.keys.size();
                }
            };
        }
    }
}
