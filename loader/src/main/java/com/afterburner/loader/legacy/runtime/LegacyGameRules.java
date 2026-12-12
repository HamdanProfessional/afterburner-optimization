package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleMap;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class LegacyGameRules {
    private static final Map<GameRule<?>, Type<?>> TYPES = new ConcurrentHashMap<>();
    private static final Map<GameRule<?>, Object> LOCAL = new ConcurrentHashMap<>();

    private LegacyGameRules() {
    }

    public static GameRule<?> register(final String name, final GameRuleCategory category, final Type<?> type) {
        final String id = snakeCase(name);
        GameRule<?> rule;
        try {
            rule = type.bool
                    ? GameRules.register(id, category, GameRuleType.BOOL, BoolArgumentType.bool(), Codec.BOOL,
                            (Boolean) type.defaultValue, FeatureFlagSet.of(), GameRuleTypeVisitor::visitBoolean,
                            (Boolean value) -> value ? 1 : 0)
                    : GameRules.register(id, category, GameRuleType.INT, IntegerArgumentType.integer(), Codec.INT,
                            (Integer) type.defaultValue, FeatureFlagSet.of(), GameRuleTypeVisitor::visitInteger,
                            (Integer value) -> value);
        } catch (final RuntimeException e) {
            rule = type.bool ? unregisteredBoolean(category, (Boolean) type.defaultValue)
                    : unregisteredInteger(category, (Integer) type.defaultValue);
        }
        TYPES.put(rule, type);
        return rule;
    }

    public static Value<?> getRule(final GameRules rules, final GameRule<?> rule) {
        return rule.defaultValue() instanceof Integer ? new IntegerValue(rules, cast(rule)) : new BooleanValue(rules, cast(rule));
    }

    public static GameRule<Boolean> doFireTick() {
        return FireTick.RULE;
    }

    public static GameRules levelDataGameRules(final LevelData data) {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.getGameRules() : LegacyGameHooks.clientGameRules();
    }

    @SuppressWarnings("unchecked")
    public static <T> T read(final GameRules rules, final GameRule<T> rule) {
        if (rule == FireTick.RULE) {
            return (T) Boolean.valueOf(read(rules, GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER) != 0);
        }
        if (rules != null && holds(rules, rule)) {
            return rules.get(rule);
        }
        final Object local = LOCAL.get(rule);
        return local != null ? (T) local : rule.defaultValue();
    }

    public static <T> void write(final GameRules rules, final GameRule<T> rule, final T value,
            final MinecraftServer server) {
        if (rule == FireTick.RULE) {
            final GameRule<Integer> radius = GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER;
            write(rules, radius, Boolean.TRUE.equals(value) ? radius.defaultValue() : 0, server);
            return;
        }
        if (rules != null && holds(rules, rule)) {
            rules.set(rule, value, server);
        } else {
            LOCAL.put(rule, value);
        }
    }

    private static boolean holds(final GameRules rules, final GameRule<?> rule) {
        final MethodHandle getter = RulesField.GETTER;
        if (getter == null) {
            return true;
        }
        try {
            return ((GameRuleMap) getter.invokeExact(rules)).has(rule);
        } catch (final Throwable e) {
            return true;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> GameRule<T> cast(final GameRule<?> rule) {
        return (GameRule<T>) rule;
    }

    static String snakeCase(final String name) {
        final StringBuilder out = new StringBuilder(name.length() + 8);
        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0 && name.charAt(i - 1) != '_') {
                    out.append('_');
                }
                out.append(Character.toLowerCase(c));
            } else if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '.' || c == '-' || c == '/') {
                out.append(c);
            } else {
                out.append('_');
            }
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }

    private static GameRule<Boolean> unregisteredBoolean(final GameRuleCategory category, final boolean value) {
        return new GameRule<>(category, GameRuleType.BOOL, BoolArgumentType.bool(), GameRuleTypeVisitor::visitBoolean,
                Codec.BOOL, flag -> flag ? 1 : 0, value, FeatureFlagSet.of());
    }

    private static GameRule<Integer> unregisteredInteger(final GameRuleCategory category, final int value) {
        return new GameRule<>(category, GameRuleType.INT, IntegerArgumentType.integer(),
                GameRuleTypeVisitor::visitInteger, Codec.INT, number -> number, value, FeatureFlagSet.of());
    }

    private static final class FireTick {
        private static final GameRule<Boolean> RULE = unregisteredBoolean(
                GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER.category(), true);
    }

    private static final class RulesField {
        private static final MethodHandle GETTER = find();

        private static MethodHandle find() {
            try {
                return MethodHandles.privateLookupIn(GameRules.class, MethodHandles.lookup())
                        .findGetter(GameRules.class, "rules", GameRuleMap.class);
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    public static final class Type<T extends Value<T>> {
        final boolean bool;
        final Object defaultValue;
        final BiConsumer<MinecraftServer, T> changed;
        public final java.util.function.Function<Type<T>, T> constructor;

        @SuppressWarnings("unchecked")
        Type(final boolean bool, final Object defaultValue, final BiConsumer<MinecraftServer, T> changed) {
            this.bool = bool;
            this.defaultValue = defaultValue;
            this.changed = changed;
            this.constructor = type -> {
                final GameRule<?> rule = type.bool
                        ? unregisteredBoolean(GameRuleCategory.MISC, (Boolean) type.defaultValue)
                        : unregisteredInteger(GameRuleCategory.MISC, (Integer) type.defaultValue);
                TYPES.put(rule, type);
                return (T) (type.bool ? new BooleanValue(null, cast(rule)) : new IntegerValue(null, cast(rule)));
            };
        }
    }

    public abstract static class Value<T extends Value<T>> {
        protected final GameRules rules;
        protected final GameRule<?> rule;

        Value(final GameRules rules, final GameRule<?> rule) {
            this.rules = rules;
            this.rule = rule;
        }

        public abstract String serialize();

        public abstract int getCommandResult();

        @SuppressWarnings("unchecked")
        protected void onChanged(final MinecraftServer server) {
            final Type<T> type = (Type<T>) TYPES.get(this.rule);
            if (type != null && type.changed != null && server != null) {
                type.changed.accept(server, (T) this);
            }
        }

        @Override
        public String toString() {
            return serialize();
        }
    }

    public static class BooleanValue extends Value<BooleanValue> {
        BooleanValue(final GameRules rules, final GameRule<Boolean> rule) {
            super(rules, rule);
        }

        public static Type<BooleanValue> create(final boolean value) {
            return new Type<>(true, value, null);
        }

        public static Type<BooleanValue> create(final boolean value,
                final BiConsumer<MinecraftServer, BooleanValue> changed) {
            return new Type<>(true, value, changed);
        }

        public boolean get() {
            return read(this.rules, LegacyGameRules.<Boolean>cast(this.rule));
        }

        public void set(final boolean value, final MinecraftServer server) {
            write(this.rules, LegacyGameRules.<Boolean>cast(this.rule), value, server);
            onChanged(server);
        }

        public void setFrom(final BooleanValue other, final MinecraftServer server) {
            set(other.get(), server);
        }

        @Override
        public String serialize() {
            return Boolean.toString(get());
        }

        @Override
        public int getCommandResult() {
            return get() ? 1 : 0;
        }
    }

    public static class IntegerValue extends Value<IntegerValue> {
        IntegerValue(final GameRules rules, final GameRule<Integer> rule) {
            super(rules, rule);
        }

        public static Type<IntegerValue> create(final int value) {
            return new Type<>(false, value, null);
        }

        public static Type<IntegerValue> create(final int value,
                final BiConsumer<MinecraftServer, IntegerValue> changed) {
            return new Type<>(false, value, changed);
        }

        public int get() {
            return read(this.rules, LegacyGameRules.<Integer>cast(this.rule));
        }

        public void set(final int value, final MinecraftServer server) {
            write(this.rules, LegacyGameRules.<Integer>cast(this.rule), value, server);
            onChanged(server);
        }

        public void setFrom(final IntegerValue other, final MinecraftServer server) {
            set(other.get(), server);
        }

        public boolean tryDeserialize(final String text) {
            try {
                set(Integer.parseInt(text), null);
                return true;
            } catch (final NumberFormatException e) {
                return false;
            }
        }

        @Override
        public String serialize() {
            return Integer.toString(get());
        }

        @Override
        public int getCommandResult() {
            return get();
        }
    }
}
