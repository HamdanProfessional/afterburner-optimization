package com.afterburner.mixin.entity;

import com.afterburner.entity.MoveTargets;
import com.afterburner.entity.SectionCounts;
import com.afterburner.world.SectionKinds;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIMoveToBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityAIMoveToBlock.class)
public abstract class MoveToBlockSearchMixin {
	@Shadow
	@Final
	private EntityCreature creature;
	@Shadow
	@Final
	private int searchLength;

	@Inject(method = "searchForDestination", at = @At("HEAD"), cancellable = true)
	private void ab$nothingNear(CallbackInfoReturnable<Boolean> cir) {
		int kind = MoveTargets.kind(((Object) this).getClass());
		if (kind == 0) return;
		World world = creature.world;
		if (world == null || !SectionCounts.plainWorld(world)) return;
		BlockPos pos = new BlockPos(creature);
		int reach = searchLength - 1;
		if (SectionKinds.noneChecked(world, pos.getX() - reach, pos.getY() - 2, pos.getZ() - reach,
				pos.getX() + reach, pos.getY(), pos.getZ() + reach, kind)) {
			cir.setReturnValue(false);
		}
	}
}
