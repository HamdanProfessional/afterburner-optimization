package com.afterburner.bench.mixin.client;

import com.afterburner.bench.client.GpuMemoryLog;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;
import java.util.function.Supplier;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlDevice")
public class GpuMemoryMixin {
	@Inject(method = "createTexture(Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII)Lcom/mojang/renderpearl/api/textures/GpuTexture;", at = @At("RETURN"))
	private void afterburner$texture(@Nullable String label, int usage, GpuFormat format, int width, int height, int layers, int mips,
			CallbackInfoReturnable<GpuTexture> cir) {
		if (GpuMemoryLog.ENABLED) GpuMemoryLog.add(cir.getReturnValue(), "texture " + format, label,
				GpuMemoryLog.textureBytes(width, height, layers, mips, format.blockSize(), (usage & 16) != 0));
	}

	@Inject(method = "createBuffer(Ljava/util/function/Supplier;IJ)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;", at = @At("RETURN"))
	private void afterburner$buffer(@Nullable Supplier<String> label, int usage, long size, CallbackInfoReturnable<GpuBuffer> cir) {
		if (GpuMemoryLog.ENABLED) GpuMemoryLog.add(cir.getReturnValue(), "buffer", label == null ? null : label.get(), size);
	}

	@Inject(method = "createBuffer(Ljava/util/function/Supplier;ILjava/nio/ByteBuffer;)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;", at = @At("RETURN"))
	private void afterburner$bufferData(@Nullable Supplier<String> label, int usage, ByteBuffer data, CallbackInfoReturnable<GpuBuffer> cir) {
		if (GpuMemoryLog.ENABLED) GpuMemoryLog.add(cir.getReturnValue(), "buffer", label == null ? null : label.get(), cir.getReturnValue().size());
	}
}
