package com.afterburner.client.mixin;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.system.FramesFirst;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class UnfocusedFpsMixin {
	@Unique
	private static final int afterburner$LIMIT = 30;

	@ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
	private int afterburner$unfocused(int limit) {
		int cap = FramesFirst.loadCap();
		if (cap > 0 && limit > cap) limit = cap;
		if (MixinFailures.failed(Features.UNFOCUSED_FPS) || limit <= afterburner$LIMIT) return limit;
		return ((Minecraft) (Object) this).isWindowActive() ? limit : afterburner$LIMIT;
	}
}
