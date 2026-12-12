package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyCriterionListeners;
import java.util.List;
import java.util.Map;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerAdvancements.class)
abstract class LegacyCriterionListenersMixin {
    @Shadow
    @Final
    private Map<CriterionTrigger<?>, Map<PlayerAdvancements.TriggerInstanceKey, ? extends CriterionTriggerInstance>> activeTriggers;

    @Inject(method = "addListener", at = @At("TAIL"))
    private void afterburnerLoader$legacyAdd(final Criterion<?> criterion, final PlayerAdvancements.TriggerInstanceKey key,
            final CallbackInfo callback) {
        LegacyCriterionListeners.add((PlayerAdvancements) (Object) this, criterion.trigger(), criterion.triggerInstance(),
                key.advancement(), key.criterion());
    }

    @Inject(method = "removeListener", at = @At("HEAD"))
    private void afterburnerLoader$legacyRemove(final CriterionTrigger<?> trigger, final PlayerAdvancements.TriggerInstanceKey key,
            final CallbackInfo callback) {
        final Map<PlayerAdvancements.TriggerInstanceKey, ? extends CriterionTriggerInstance> instances = activeTriggers.get(trigger);
        final CriterionTriggerInstance instance = instances == null ? null : instances.get(key);
        if (instance != null) {
            LegacyCriterionListeners.remove((PlayerAdvancements) (Object) this, trigger, instance, key.advancement(), key.criterion());
        }
    }

    @Inject(method = "clearTriggers", at = @At("HEAD"))
    private void afterburnerLoader$legacyClear(final CallbackInfo callback) {
        for (final CriterionTrigger<?> trigger : List.copyOf(activeTriggers.keySet())) {
            LegacyCriterionListeners.clear((PlayerAdvancements) (Object) this, trigger);
        }
    }
}
