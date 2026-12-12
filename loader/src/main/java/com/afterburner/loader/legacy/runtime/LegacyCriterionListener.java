package com.afterburner.loader.legacy.runtime;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.server.PlayerAdvancements;

public record LegacyCriterionListener<T extends CriterionTriggerInstance>(T trigger, AdvancementHolder advancement, String criterion) {
    public void run(final PlayerAdvancements advancements) {
        advancements.award(advancement, criterion);
    }
}
