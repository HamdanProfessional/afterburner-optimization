package com.afterburner.loader.api.content;

import com.google.gson.JsonElement;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public interface ContentRegistry {
    BlockBuilder block(String name);

    BlockBuilder block(String name, BlockKind kind);

    ItemBuilder item(String name);

    FluidBuilder fluid(String name);

    EffectBuilder effect(String name);

    EnchantmentBuilder enchantment(String name);

    AdvancementBuilder advancement(String name);

    Recipes recipes();

    LootModifiers loot();

    void tag(String registry, String tagId, String... values);

    void dataFile(String path, JsonElement json);

    void dataText(String path, String text);

    void assetFile(String path, JsonElement json);

    Optional<HotBlock> findBlock(String id);

    Optional<HotItem> findItem(String id);

    Optional<HotFluid> findFluid(String id);

    Optional<HotEffect> findEffect(String id);

    Identifier resolve(String id);

    ItemStack stack(String id, int count);
}
