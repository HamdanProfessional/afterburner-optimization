package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.storage.loot.entries.AlternativesEntry;
import net.minecraft.world.level.storage.loot.entries.DynamicLoot;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.EntryGroup;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.entries.SequentialEntry;
import net.minecraft.world.level.storage.loot.entries.TagEntry;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class LegacyLootTypeHooks {
    private LegacyLootTypeHooks() {
    }

    public static MapCodec<? extends LootItemFunction> functionCodec(final LootItemFunction self, final MethodHandle getType) {
        final Object type = type(self, getType);
        if (type instanceof LegacyLootItemFunctionType<?> legacy) {
            return legacy.codec();
        }
        throw missing(self, type);
    }

    public static MapCodec<? extends LootItemCondition> conditionCodec(final LootItemCondition self, final MethodHandle getType) {
        final Object type = type(self, getType);
        if (type instanceof LegacyLootItemConditionType legacy) {
            return legacy.codec();
        }
        throw missing(self, type);
    }

    public static MapCodec<? extends LootPoolEntryContainer> entryCodec(final LootPoolEntryContainer self,
            final MethodHandle getType) {
        final Object type = type(self, getType);
        if (type instanceof LegacyLootPoolEntryType legacy) {
            return legacy.codec();
        }
        throw missing(self, type);
    }

    private static Object type(final Object self, final MethodHandle getType) {
        try {
            return (Object) getType.invoke(self);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    private static IllegalStateException missing(final Object self, final Object type) {
        return new IllegalStateException("1.21 loot class " + self.getClass().getName() + " names no loot type (" + type + ")");
    }

    public static LegacyLootItemFunctionType<?> functionType(final LootItemFunction self) {
        return LegacyLootItemFunctionType.of(self.codec());
    }

    public static LegacyLootItemConditionType conditionType(final LootItemCondition self) {
        return LegacyLootItemConditionType.of(self.codec());
    }

    public static LegacyLootPoolEntryType entryType(final LootPoolEntryContainer self) {
        return LegacyLootPoolEntryType.of(self.codec());
    }

    public static LegacyLootPoolEntryType entryEmpty() {
        return LegacyLootPoolEntryType.of(EmptyLootItem.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entryItem() {
        return LegacyLootPoolEntryType.of(LootItem.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entryLootTable() {
        return LegacyLootPoolEntryType.of(NestedLootTable.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entryDynamic() {
        return LegacyLootPoolEntryType.of(DynamicLoot.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entryTag() {
        return LegacyLootPoolEntryType.of(TagEntry.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entryAlternatives() {
        return LegacyLootPoolEntryType.of(AlternativesEntry.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entrySequence() {
        return LegacyLootPoolEntryType.of(SequentialEntry.MAP_CODEC);
    }

    public static LegacyLootPoolEntryType entryGroup() {
        return LegacyLootPoolEntryType.of(EntryGroup.MAP_CODEC);
    }
}
