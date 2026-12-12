package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class LegacyTieredItem extends Item {
    private final LegacyTier tier;

    public LegacyTieredItem(final LegacyTier tier, final Item.Properties properties) {
        super(LegacyTier.common(tier, properties));
        this.tier = tier;
    }

    public LegacyTier getTier() {
        return tier;
    }

    public int getEnchantmentValue() {
        return tier.getEnchantmentValue();
    }

    public boolean isValidRepairItem(final ItemStack toRepair, final ItemStack repair) {
        try {
            return tier.getRepairIngredient().test(repair);
        } catch (final RuntimeException | LinkageError e) {
            return false;
        }
    }
}
