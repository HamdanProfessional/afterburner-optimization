package com.afterburner.mixin.spawn;

import com.afterburner.spawn.SpawnCensus;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.world.level.LocalMobCapCalculator$MobCounts")
public abstract class EaMobCountsMixin implements SpawnCensus.Counts {
	@Shadow
	@Final
	private Object2IntMap<MobCategory> counts;

	@Override
	public void afterburner$add(MobCategory category, int n) {
		counts.computeInt(category, (k, count) -> count == null ? n : count + n);
	}
}
