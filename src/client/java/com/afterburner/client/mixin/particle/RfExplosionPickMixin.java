package com.afterburner.client.mixin.particle;

import com.afterburner.client.perf.PrefixPick;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.client.multiplayer.ClientExplosionTracker;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientExplosionTracker.class)
@SuppressWarnings({"rawtypes", "unchecked"})
public class RfExplosionPickMixin {
	@Unique
	private int[] afterburner$prefix;

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/random/WeightedRandom;getTotalWeight(Ljava/util/List;Ljava/util/function/ToIntFunction;)I"))
	private int afterburner$total(List items, ToIntFunction weight, Operation<Integer> original) {
		int total = original.call(items, weight);
		afterburner$prefix = PrefixPick.build(items.size(), i -> weight.applyAsInt(items.get(i)));
		return total;
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/random/WeightedRandom;getRandomItem(Lnet/minecraft/util/RandomSource;Ljava/util/List;ILjava/util/function/ToIntFunction;)Ljava/util/Optional;"))
	private Optional afterburner$pick(RandomSource random, List items, int totalWeight, ToIntFunction weight, Operation<Optional> original) {
		int[] prefix = afterburner$prefix;
		if (prefix == null || prefix.length != items.size() || totalWeight <= 0) {
			return original.call(random, items, totalWeight, weight);
		}
		int index = PrefixPick.find(prefix, random.nextInt(totalWeight));
		return index < 0 ? Optional.empty() : Optional.of(items.get(index));
	}
}
