package com.afterburner.client.mixin.render;

import com.afterburner.client.render.BulkTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(BufferBuilder.class)
public abstract class VbBufferMixin implements BulkTarget {
	@Shadow
	@Final
	private ByteBufferBuilder buffer;
	@Shadow
	private long vertexPointer;
	@Shadow
	private int vertices;
	@Shadow
	@Final
	private boolean fastFormat;
	@Shadow
	@Final
	private boolean fullFormat;
	@Shadow
	@Final
	private int vertexSize;

	@Shadow
	protected abstract void ensureBuilding();

	@Shadow
	protected abstract void endLastVertex();

	@Override
	public long afterburner$reserveBulk(int n) {
		if (!fastFormat || !fullFormat || ((Object) this).getClass() != BufferBuilder.class) return 0L;
		ensureBuilding();
		endLastVertex();
		if (vertices + n - 1 >= 16777215) throw new IllegalStateException("Trying to write too many vertices (>16777215) into BufferBuilder");
		vertices += n;
		long pointer = buffer.reserve(n * vertexSize);
		vertexPointer = pointer + (long) (n - 1) * vertexSize;
		return pointer;
	}

	@Override
	public long afterburner$reserveBulkBlock(int n) {
		if (!fastFormat || fullFormat || ((Object) this).getClass() != BufferBuilder.class) return 0L;
		ensureBuilding();
		endLastVertex();
		if (vertices + n - 1 >= 16777215) throw new IllegalStateException("Trying to write too many vertices (>16777215) into BufferBuilder");
		vertices += n;
		long pointer = buffer.reserve(n * vertexSize);
		vertexPointer = pointer + (long) (n - 1) * vertexSize;
		return pointer;
	}
}
