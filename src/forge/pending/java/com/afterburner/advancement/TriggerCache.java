package com.afterburner.advancement;

import org.jspecify.annotations.Nullable;

public interface TriggerCache {
	int afterburner$version();

	@Nullable InventoryTriggerIndex afterburner$index();

	void afterburner$index(@Nullable InventoryTriggerIndex index);
}
