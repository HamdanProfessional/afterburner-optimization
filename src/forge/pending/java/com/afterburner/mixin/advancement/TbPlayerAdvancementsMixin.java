package com.afterburner.mixin.advancement;

import com.afterburner.advancement.InventoryTriggerIndex;
import com.afterburner.advancement.TriggerCache;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerAdvancements.class)
public abstract class TbPlayerAdvancementsMixin implements TriggerCache {
	@Unique
	private int afterburner$version;
	@Unique
	private InventoryTriggerIndex afterburner$index;

	@Inject(method = "addListener", at = @At("HEAD"))
	private void afterburner$added(CallbackInfo ci) {
		afterburner$version++;
	}

	@Inject(method = "removeListener", at = @At("HEAD"))
	private void afterburner$removed(CallbackInfo ci) {
		afterburner$version++;
	}

	@Override
	public int afterburner$version() {
		return afterburner$version;
	}

	@Override
	public InventoryTriggerIndex afterburner$index() {
		return afterburner$index;
	}

	@Override
	public void afterburner$index(InventoryTriggerIndex index) {
		afterburner$index = index;
	}
}
