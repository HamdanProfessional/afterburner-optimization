package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.StructureSearch;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.StructureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class SearchManagerMixin {
	@ModifyReturnValue(method = "structureManager", at = @At("RETURN"))
	private StructureManager afterburner$searchThreadsOwn(StructureManager manager) {
		if (MixinFailures.failed(Features.ASYNC_STRUCTURE_SEARCH)) return manager;
		return StructureSearch.onSearchThread() ? StructureSearch.manager((ServerLevel) (Object) this) : manager;
	}
}
