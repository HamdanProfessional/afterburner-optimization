package com.afterburner.mixin.explosion;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.explosion.ExplosionDrops;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

@Mixin(ServerExplosion.class)
public class XaDropsMixin {
	@WrapMethod(method = "interactWithBlocks")
	private void afterburner$interact(List<BlockPos> targetBlocks, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_EXPLOSION_DROPS)) {
			original.call(targetBlocks);
			return;
		}
		ExplosionDrops mine = new ExplosionDrops(ExplosionDrops.current);
		ExplosionDrops.current = mine;
		try {
			original.call(targetBlocks);
			mine.finish();
		} finally {
			ExplosionDrops.current = mine.outer;
		}
	}

	@WrapMethod(method = "addOrAppendStack")
	private static void afterburner$addOrAppend(List<?> stacks, ItemStack stack, BlockPos pos, Operation<Void> original) {
		ExplosionDrops mine = ExplosionDrops.current;
		if (mine == null || !mine.serves(stacks, stack)) {
			original.call(stacks, stack, pos);
			return;
		}
		mine.add((collectors, s, p) -> original.call(collectors, s, p), stack, pos);
	}
}
