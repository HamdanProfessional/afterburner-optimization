package com.afterburner.loader.content.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

public final class HotLootModifier extends LootModifier {
    public static final MapCodec<HotLootModifier> CODEC = RecordCodecBuilder.mapCodec(
            instance -> codecStart(instance).apply(instance, HotLootModifier::new));

    public HotLootModifier(final LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(final LootTable table, final ObjectArrayList<ItemStack> generatedLoot,
                                                 final LootContext context) {
        Identifier tableId = context.getQueriedLootTableId();
        if (tableId == null) {
            tableId = table.getLootTableId();
        }
        if (tableId != null) {
            LootRules.apply(tableId, generatedLoot, context);
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
