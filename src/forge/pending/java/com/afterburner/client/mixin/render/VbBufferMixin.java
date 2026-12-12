package com.afterburner.client.mixin.render;

import com.afterburner.client.render.BulkTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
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
	private PrimitiveTopology primitiveTopology;
	@Shadow
	@Final
	private boolean entityFormat;
	@Shadow
	@Final
	private boolean blockFormat;
	@Shadow
	@Final
	private int vertexSize;

	@Shadow
	protected abstract void ensureBuilding();

	@Shadow
	protected abstract void endLastVertex();

	@Override
	public long afterburner$reserveBulk(int n) {
		if (!entityFormat || primitiveTopology == PrimitiveTopology.LINES || ((Object) this).getClass() != BufferBuilder.class) return 0L;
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
		if (!blockFormat || primitiveTopology == PrimitiveTopology.LINES || ((Object) this).getClass() != BufferBuilder.class) return 0L;
		ensureBuilding();
		endLastVertex();
		if (vertices + n - 1 >= 16777215) throw new IllegalStateException("Trying to write too many vertices (>16777215) into BufferBuilder");
		vertices += n;
		long pointer = buffer.reserve(n * vertexSize);
		vertexPointer = pointer + (long) (n - 1) * vertexSize;
		return pointer;
	}
}
