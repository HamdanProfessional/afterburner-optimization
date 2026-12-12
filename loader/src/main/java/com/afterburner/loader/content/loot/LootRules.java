package com.afterburner.loader.content.loot;

import com.afterburner.loader.api.content.LootModifiers;
import com.afterburner.loader.content.HotCalls;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

public final class LootRules {
    private static final List<Rule> RULES = new CopyOnWriteArrayList<>();
    private static volatile Function<String, Identifier> resolver = Identifier::tryParse;
    private static volatile Function<String, String> patternResolver = Function.identity();

    private LootRules() {}

    public static void setResolvers(final Function<String, Identifier> itemResolver,
                                    final Function<String, String> tablePatternResolver) {
        resolver = itemResolver;
        patternResolver = tablePatternResolver;
    }

    public static void add(final String owner, final String pattern, final Action action) {
        RULES.add(new Rule(owner, pattern, action));
    }

    public static void removeOwner(final String owner) {
        RULES.removeIf(rule -> rule.owner.equals(owner));
    }

    static void apply(final Identifier tableId, final List<ItemStack> drops, final LootContext context) {
        if (RULES.isEmpty()) {
            return;
        }
        final String table = tableId.toString();
        for (final Rule rule : RULES) {
            if (!matches(patternResolver.apply(rule.pattern), table)) {
                continue;
            }
            try {
                rule.action.apply(drops, context);
            } catch (final Throwable t) {
                HotCalls.report(rule.owner + ":" + rule.pattern, "loot", t);
            }
        }
    }

    static boolean matches(final String pattern, final String table) {
        if (pattern == null || pattern.isEmpty() || "*".equals(pattern)) {
            return true;
        }
        if (pattern.endsWith("*")) {
            return table.startsWith(pattern.substring(0, pattern.length() - 1));
        }
        return table.equals(pattern);
    }

    public static Item item(final String id) {
        final Identifier resolved = id == null ? null : resolver.apply(id);
        if (resolved == null) {
            return Items.AIR;
        }
        return BuiltInRegistries.ITEM.getOptional(resolved).orElse(Items.AIR);
    }

    @FunctionalInterface
    public interface Action {
        void apply(List<ItemStack> drops, LootContext context);
    }

    public static Action add(final String itemId, final int min, final int max, final float chance) {
        return (drops, context) -> {
            if (chance < 1.0F && context.getRandom().nextFloat() >= chance) {
                return;
            }
            final Item item = item(itemId);
            if (item == Items.AIR) {
                return;
            }
            final int lo = Math.max(0, Math.min(min, max));
            final int hi = Math.max(min, max);
            final int count = lo + (hi > lo ? context.getRandom().nextInt(hi - lo + 1) : 0);
            if (count > 0) {
                drops.add(new ItemStack(item, count));
            }
        };
    }

    public static Action remove(final String itemId) {
        return (drops, context) -> {
            final Item item = item(itemId);
            drops.removeIf(stack -> stack.is(item));
        };
    }

    public static Action replace(final String fromItem, final String toItem) {
        return (drops, context) -> {
            final Item from = item(fromItem);
            final Item to = item(toItem);
            if (from == Items.AIR || to == Items.AIR) {
                return;
            }
            for (int i = 0; i < drops.size(); i++) {
                final ItemStack stack = drops.get(i);
                if (stack.is(from)) {
                    drops.set(i, new ItemStack(to, stack.getCount()));
                }
            }
        };
    }

    public static Action custom(final LootModifiers.LootRule rule) {
        return rule::apply;
    }

    private record Rule(String owner, String pattern, Action action) {
    }
}
