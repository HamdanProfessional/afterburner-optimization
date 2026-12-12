package com.afterburner.client.mixin.memory;

import com.afterburner.client.memory.ProgramShare;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlProgram.class)
public class SharedProgramMixin {
	@Inject(method = "close", at = @At("HEAD"), cancellable = true)
	private void afterburner$keepWhileShared(CallbackInfo ci) {
		if (ProgramShare.release((GlProgram) (Object) this)) ci.cancel();
	}
}
