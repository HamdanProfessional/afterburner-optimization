package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.StructureSearch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureManager.class)
public abstract class SearchReferenceMixin {
	@Shadow
	@Final
	private LevelAccessor level;

	@Inject(method = "addReference", at = @At("TAIL"))
	private void afterburner$tellServerThread(StructureStart start, CallbackInfo ci) {
		if (MixinFailures.failed(Features.ASYNC_STRUCTURE_SEARCH)) return;
		if (StructureSearch.onSearchThread() && level instanceof ServerLevel serverLevel) {
			serverLevel.getServer().execute(() -> ((ServerLevelStructureCheckAccessor) serverLevel).afterburner$structureCheck()
					.incrementReference(start.getChunkPos(), start.getStructure()));
		}
	}
}
