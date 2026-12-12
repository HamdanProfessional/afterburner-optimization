package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.memory.ShaderCompilerIdle;
import com.mojang.renderpearl.frontend.shaders.GlslCompiler;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.lwjgl.util.shaderc.Shaderc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlslCompiler.class)
public abstract class ShaderCompilerIdleMixin implements ShaderCompilerIdle.Pool {
	@Shadow
	@Final
	private LongArrayList compilers;
	@Unique
	private volatile long afterburner$lastUse = System.nanoTime();

	@Inject(method = "<init>", at = @At("TAIL"))
	private void afterburner$track(boolean isZeroToOne, boolean shaderDrawParameters, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_SHADER_COMPILER)) return;
		ShaderCompilerIdle.track(this);
	}

	@Inject(method = "releaseCompiler", at = @At("HEAD"))
	private void afterburner$used(long compiler, CallbackInfo ci) {
		afterburner$lastUse = System.nanoTime();
	}

	@Override
	public int afterburner$releaseIdle(long idleNanos) {
		synchronized (this) {
			if (compilers.isEmpty() || System.nanoTime() - afterburner$lastUse < idleNanos) return 0;
			int released = compilers.size();
			compilers.forEach(Shaderc::shaderc_compiler_release);
			compilers.clear();
			return released;
		}
	}
}
