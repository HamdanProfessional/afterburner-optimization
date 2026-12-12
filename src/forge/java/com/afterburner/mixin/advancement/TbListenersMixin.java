package com.afterburner.mixin.advancement;

import com.afterburner.advancement.TbListeners;
import com.afterburner.advancement.TriggerCache;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(SimpleCriterionTrigger.class)
public abstract class TbListenersMixin implements TbListeners {
	@Shadow
	@Final
	private Map<PlayerAdvancements, ?> players;

	@Inject(method = "addPlayerListener", at = @At("HEAD"))
	private void afterburner$added(PlayerAdvancements advancements, CriterionTrigger.Listener<?> listener, CallbackInfo ci) {
		if (advancements instanceof TriggerCache cache) cache.afterburner$bump();
	}

	@Inject(method = "removePlayerListener", at = @At("HEAD"))
	private void afterburner$removed(PlayerAdvancements advancements, CriterionTrigger.Listener<?> listener, CallbackInfo ci) {
		if (advancements instanceof TriggerCache cache) cache.afterburner$bump();
	}

	@Inject(method = "removePlayerListeners", at = @At("HEAD"))
	private void afterburner$removedAll(PlayerAdvancements advancements, CallbackInfo ci) {
		if (advancements instanceof TriggerCache cache) cache.afterburner$bump();
	}

	@Override
	public Map<PlayerAdvancements, ?> afterburner$players() {
		return players;
	}
}
