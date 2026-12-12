package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.ClimateIndex;
import com.afterburner.worldgen.ClimateSearcher;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Climate.ParameterList.class)
public abstract class ClimateListMixin<T> implements ClimateSearcher {
	@Unique
	private ClimateIndex afterburner$index;
	@Unique
	private boolean afterburner$built;

	@SuppressWarnings("unchecked")
	@WrapMethod(method = "findValueIndex(Lnet/minecraft/world/level/biome/Climate$TargetPoint;)Ljava/lang/Object;")
	private T afterburner$findValueIndex(Climate.TargetPoint target, Operation<T> original) {
		if (MixinFailures.failed(Features.FAST_BIOME_SEARCH)) return original.call(target);
		ClimateIndex index = afterburner$climateIndex();
		if (index == null) return original.call(target);
		if (!ClimateIndex.CHECK) return (T) index.search(target);
		Object start = index.last();
		index.search(target);
		Object ours = index.last();
		index.restore(start);
		T vanilla = original.call(target);
		ClimateIndex.compare(ours, index.last());
		return vanilla;
	}

	@Override
	public ClimateIndex afterburner$climateIndex() {
		ClimateIndex index = afterburner$index;
		if (index == null) {
			if (afterburner$built) return null;
			synchronized (this) {
				if (!afterburner$built) {
					afterburner$index = ClimateIndex.of((Climate.ParameterList<?>) (Object) this);
					afterburner$built = true;
				}
				index = afterburner$index;
			}
		}
		return index;
	}
}
