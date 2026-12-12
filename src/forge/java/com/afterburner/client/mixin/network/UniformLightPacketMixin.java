package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.light.UniformLight;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
public abstract class UniformLightPacketMixin {
	@ModifyExpressionValue(method = "readSectionList", at = @At(value = "NEW", target = "([B)Lnet/minecraft/world/level/chunk/DataLayer;"))
	private DataLayer afterburner$compact(DataLayer layer) {
		return MixinFailures.failed(Features.UNIFORM_LIGHT) ? layer : UniformLight.compact(layer);
	}
}
