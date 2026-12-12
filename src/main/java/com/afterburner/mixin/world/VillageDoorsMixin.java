package com.afterburner.mixin.world;

import com.afterburner.entity.SectionCounts;
import com.afterburner.world.SectionKinds;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.VillageCollection;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillageCollection.class)
public abstract class VillageDoorsMixin {
	@Shadow
	private World world;

	@Inject(method = "addDoorsAround", at = @At("HEAD"), cancellable = true)
	private void ab$noDoors(BlockPos central, CallbackInfo ci) {
		World w = world;
		if (w == null || !SectionCounts.plainWorld(w)) return;
		if (SectionKinds.noneChecked(w, central.getX() - 16, central.getY() - 4, central.getZ() - 16,
				central.getX() + 15, central.getY() + 3, central.getZ() + 15, SectionKinds.DOOR)) {
			ci.cancel();
		}
	}
}
