package com.afterburner.loader.content;

import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.api.content.FluidSpec;
import com.afterburner.loader.content.block.SlotBlockProperties;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootTable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class StateMutator {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static volatile boolean warned;

    private StateMutator() {}

    public static void apply(final BlockSlot slot) {
        final Block block = slot.block();
        final BlockSpec spec = slot.spec();
        try {
            set(BlockBehaviour.class, block, "hasCollision", spec.collision);
            set(BlockBehaviour.class, block, "explosionResistance", Math.max(0.0F, spec.resistance));
            set(BlockBehaviour.class, block, "isRandomlyTicking", true);
            set(BlockBehaviour.class, block, "soundType", soundType(spec.sound));
            set(BlockBehaviour.class, block, "friction", spec.friction);
            set(BlockBehaviour.class, block, "speedFactor", spec.speedFactor);
            set(BlockBehaviour.class, block, "jumpFactor", spec.jumpFactor);
            set(BlockBehaviour.class, block, "bounceRestitution", spec.bounce);
            set(BlockBehaviour.class, block, "fallDistanceReduction", spec.fallDamageReduction);
            set(BlockBehaviour.class, block, "drops", lootTable(slot));

            final MapColor mapColor = mapColor(spec.mapColor);
            final PushReaction push = pushReaction(spec.pushReaction);
            final boolean occludes = spec.occludes && spec.collision;
            for (final BlockState state : block.getStateDefinition().getPossibleStates()) {
                final boolean active = SlotBlockProperties.isActive(state);
                final int light = active && spec.activeLight >= 0 ? spec.activeLight : spec.light;
                set(BlockBehaviour.BlockStateBase.class, state, "lightEmission", Math.max(0, Math.min(15, light)));
                set(BlockBehaviour.BlockStateBase.class, state, "pushReaction", push);
                set(BlockBehaviour.BlockStateBase.class, state, "mapColor", mapColor);
                set(BlockBehaviour.BlockStateBase.class, state, "destroySpeed", spec.hardness);
                set(BlockBehaviour.BlockStateBase.class, state, "requiresCorrectToolForDrops", spec.requiresTool);
                set(BlockBehaviour.BlockStateBase.class, state, "canOcclude", occludes);
                set(BlockBehaviour.BlockStateBase.class, state, "replaceable", spec.replaceable);
                set(BlockBehaviour.BlockStateBase.class, state, "ignitedByLava", spec.flammability > 0);
                state.initCache();
            }
        } catch (final ReflectiveOperationException | RuntimeException e) {
            warnOnce(e);
        }
    }

    public static void applyFluid(final FluidSlot slot) {
        final FluidSpec spec = slot.spec();
        try {
            for (final BlockState state : slot.block().getStateDefinition().getPossibleStates()) {
                set(BlockBehaviour.BlockStateBase.class, state, "lightEmission", Math.max(0, Math.min(15, spec.light)));
                state.initCache();
            }
            set(BlockBehaviour.class, slot.block(), "explosionResistance", spec.explosionResistance);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            warnOnce(e);
        }
    }

    private static Optional<ResourceKey<LootTable>> lootTable(final BlockSlot slot) {
        final BlockSpec spec = slot.spec();
        if (!slot.isBound() || "none".equals(spec.drops)) {
            return Optional.empty();
        }
        if ("table".equals(spec.drops) && spec.lootTable != null) {
            final Identifier table = Identifier.tryParse(spec.lootTable);
            if (table != null) {
                return Optional.of(ResourceKey.create(Registries.LOOT_TABLE, table));
            }
        }
        final Identifier hot = slot.hotId();
        return Optional.of(ResourceKey.create(Registries.LOOT_TABLE,
                Identifier.fromNamespaceAndPath(hot.getNamespace(), "blocks/" + hot.getPath())));
    }

    public static SoundType soundType(final String name) {
        final Object value = staticConstant(SoundType.class, name);
        return value instanceof SoundType sound ? sound : SoundType.STONE;
    }

    public static MapColor mapColor(final String name) {
        final Object value = staticConstant(MapColor.class, name);
        if (value instanceof MapColor color) {
            return color;
        }
        final Object prefixed = staticConstant(MapColor.class, "color_" + name);
        return prefixed instanceof MapColor color ? color : MapColor.STONE;
    }

    public static PushReaction pushReaction(final String name) {
        final String key = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "destroy", "popped", "break" -> PushReaction.POPPED;
            case "block", "immovable", "immoveable" -> PushReaction.IMMOVEABLE;
            case "push_only", "push" -> PushReaction.PUSH;
            case "ignore", "ignore_entity" -> PushReaction.IGNORE_ENTITY;
            default -> PushReaction.PUSH_PULL;
        };
    }

    private static Object staticConstant(final Class<?> type, final String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            final Field field = type.getField(name.trim().toUpperCase(Locale.ROOT).replace(' ', '_'));
            return Modifier.isStatic(field.getModifiers()) ? field.get(null) : null;
        } catch (final ReflectiveOperationException e) {
            return null;
        }
    }

    static void set(final Class<?> owner, final Object target, final String name, final Object value)
            throws ReflectiveOperationException {
        final Field field = FIELDS.computeIfAbsent(owner.getName() + "#" + name, key -> {
            try {
                final Field f = owner.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (final NoSuchFieldException e) {
                throw new IllegalStateException("Missing field " + key, e);
            }
        });
        field.set(target, value);
    }

    private static void warnOnce(final Exception e) {
        if (!warned) {
            warned = true;
            LOGGER.warn("Afterburner could not update block properties in place; some hot block "
                    + "properties (hardness, light, sound, collision) may keep their previous values", e);
        }
    }
}
