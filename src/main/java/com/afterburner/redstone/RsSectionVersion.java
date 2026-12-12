package com.afterburner.redstone;

public interface RsSectionVersion {
	int LOG = 16;

	int afterburner$uid();

	int afterburner$count();

	int afterburner$changedNear(int since, int x, int y, int z, int reads);
}
