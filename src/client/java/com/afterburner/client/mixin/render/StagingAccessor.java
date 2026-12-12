package com.afterburner.client.mixin.render;

import com.mojang.blaze3d.vertex.StagingBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.ByteBuffer;

@Mixin(StagingBuffer.class)
public interface StagingAccessor {
	@Accessor("nextWriteOffset")
	int afterburner$nextWriteOffset();

	@Invoker("getWriteBuffer")
	ByteBuffer afterburner$writeBuffer();
}
