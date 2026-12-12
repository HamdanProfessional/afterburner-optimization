package com.afterburner.mixin.advancement;

import com.afterburner.advancement.InventoryTriggerIndex;
import com.afterburner.advancement.TriggerCache;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PlayerAdvancements.class)
public abstract class TbPlayerAdvancementsMixin implements TriggerCache {
	@Unique
	private int afterburner$version;
	@Unique
	private InventoryTriggerIndex afterburner$index;

	@Override
	public void afterburner$bump() {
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
