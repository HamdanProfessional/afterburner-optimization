package com.afterburner.loader.legacy.runtime;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.trading.MerchantOffer;

public final class LegacyVillagerTrades {
    private LegacyVillagerTrades() {
    }

    public interface ItemListing {
        MerchantOffer getOffer(Entity trader, RandomSource random);
    }
}
