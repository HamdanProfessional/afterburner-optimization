package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.PositionalRandoms;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.world.level.levelgen.material.condition.VerticalGradientCondition$1")
public abstract class AlGradientMixin {
	@Shadow
	@Final
	int val$trueAtAndBelow;
	@Shadow
	@Final
	int val$falseAtAndAbove;
	@Shadow
	@Final
	PositionalRandomFactory val$randomFactory;

	@Unique
	private static final boolean FAST = Features.FAST_NOISE.enabled();

	@Overwrite
	protected boolean compute() {
		MaterialRuleContext context = ((LazyYContextAccessor) this).afterburner$context();
		int y = context.blockY();
		if (y <= val$trueAtAndBelow) return true;
		if (y >= val$falseAtAndAbove) return false;
		double probability = Mth.map(y, val$trueAtAndBelow, val$falseAtAndAbove, 1.0, 0.0);
		PositionalRandomFactory factory = val$randomFactory;
		if (FAST && PositionalRandoms.handles(factory) && !MixinFailures.failed(Features.FAST_NOISE)) {
			return PositionalRandoms.nextFloat(factory, context.blockX(), y, context.blockZ()) < probability;
		}
		RandomSource random = factory.at(context.blockX(), y, context.blockZ());
		return random.nextFloat() < probability;
	}
}
