package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.LightSame;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
public abstract class NlLightSameMixin {
	@Unique
	private boolean afterburner$same;

	@WrapOperation(method = "readSectionList", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
	private void afterburner$compare(LevelLightEngine engine, LightLayer layer, SectionPos pos, DataLayer data, Operation<Void> original) {
		this.afterburner$same = false;
		if (!MixinFailures.failed(Features.LIGHT_SAME_SKIP) && (Features.LIGHT_SAME_SKIP.enabled() || LightSame.CHECK)) {
			this.afterburner$same = LightSame.same(engine, layer, pos, data);
		}
		original.call(engine, layer, pos, data);
	}

	@WrapOperation(method = "readSectionList", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;setSectionDirtyWithNeighbors(III)V"))
	private void afterburner$mark(ClientLevel level, int x, int y, int z, Operation<Void> original) {
		if (this.afterburner$same && !LightSame.CHECK && Features.LIGHT_SAME_SKIP.enabled()) return;
		original.call(level, x, y, z);
	}
}
