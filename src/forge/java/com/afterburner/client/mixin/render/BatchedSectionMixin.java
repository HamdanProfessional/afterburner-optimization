package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.BatchedBuffer;
import com.afterburner.client.render.BatchedSection;
import com.afterburner.client.render.ChunkBatcher;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicIntegerArray;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public class BatchedSectionMixin implements BatchedSection {
	@Unique
	private static final byte AFTERBURNER$UNKNOWN = 0, AFTERBURNER$EMPTY = 1, AFTERBURNER$PRESENT = 2;

	@Shadow
	@Final
	private Map<RenderType, VertexBuffer> buffers;
	@Unique
	private ChunkBatcher.SectionMesh[] afterburner$meshes;
	@Unique
	private AtomicIntegerArray afterburner$versions;
	@Unique
	private int[] afterburner$builtVersions, afterburner$frameAt, afterburner$frameIndex;
	@Unique
	private int afterburner$listStamp;
	@Unique
	private SectionRenderDispatcher.CompiledSection afterburner$compiledSeen;
	@Unique
	private byte[] afterburner$empty;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void afterburner$tagBuffers(CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		if (!ChunkBatcher.viewAreaSections) return;
		int layers = ChunkBatcher.LAYERS.size();
		afterburner$meshes = new ChunkBatcher.SectionMesh[layers];
		afterburner$versions = new AtomicIntegerArray(layers);
		afterburner$builtVersions = new int[layers];
		afterburner$frameAt = new int[layers];
		afterburner$frameIndex = new int[layers];
		afterburner$empty = new byte[layers];
		for (Map.Entry<RenderType, VertexBuffer> entry : buffers.entrySet()) {
			((BatchedBuffer) entry.getValue()).afterburner$tag((SectionRenderDispatcher.RenderSection) (Object) this,
					ChunkBatcher.LAYERS.indexOf(entry.getKey()));
		}
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void afterburner$release(CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		if (afterburner$meshes == null) return;
		int released = ChunkBatcher.release(afterburner$meshes);
		if (released == 0) return;
		for (int layer = 0; layer < afterburner$meshes.length; layer++) {
			if ((released >> layer & 1) != 0) afterburner$meshChanged(layer);
		}
		ChunkBatcher.changed((SectionRenderDispatcher.RenderSection) (Object) this);
	}

	@Inject(method = "setCompiled", at = @At("RETURN"))
	private void afterburner$compiled(SectionRenderDispatcher.CompiledSection compiled, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		if (afterburner$meshes == null) return;
		boolean changed = false;
		for (int layer = 0; layer < afterburner$meshes.length; layer++) {
			if (afterburner$meshes[layer] != null && compiled.isEmpty(ChunkBatcher.LAYERS.get(layer))) {
				afterburner$meshChanged(layer);
				changed = true;
			}
		}
		if (changed) ChunkBatcher.changed((SectionRenderDispatcher.RenderSection) (Object) this);
	}

	@Override
	public ChunkBatcher.SectionMesh[] afterburner$meshes() {
		ChunkBatcher.SectionMesh[] meshes = afterburner$meshes;
		if (meshes == null) afterburner$meshes = meshes = new ChunkBatcher.SectionMesh[ChunkBatcher.LAYERS.size()];
		return meshes;
	}

	@Override
	public void afterburner$meshChanged(int layer) {
		if (afterburner$versions == null) return;
		afterburner$versions.incrementAndGet(layer);
	}

	@Override
	public int afterburner$meshVersion(int layer) {
		return afterburner$versions == null ? 0 : afterburner$versions.get(layer);
	}

	@Override
	public int afterburner$builtVersion(int layer) {
		return afterburner$builtVersions == null ? 0 : afterburner$builtVersions[layer];
	}

	@Override
	public void afterburner$built(int layer, int version) {
		if (afterburner$builtVersions == null) return;
		afterburner$builtVersions[layer] = version;
	}

	@Override
	public int afterburner$frameAt(int layer) {
		return afterburner$frameAt == null ? 0 : afterburner$frameAt[layer];
	}

	@Override
	public int afterburner$frameIndex(int layer) {
		return afterburner$frameIndex == null ? -1 : afterburner$frameIndex[layer];
	}

	@Override
	public void afterburner$inFrame(int layer, int stamp, int index) {
		if (afterburner$frameAt == null) return;
		afterburner$frameAt[layer] = stamp;
		afterburner$frameIndex[layer] = index;
	}

	@Override
	public int afterburner$listStamp() {
		return afterburner$listStamp;
	}

	@Override
	public void afterburner$listStamp(int stamp) {
		afterburner$listStamp = stamp;
	}

	@Override
	public boolean afterburner$isEmpty(int layer) {
		SectionRenderDispatcher.CompiledSection compiled = ((SectionRenderDispatcher.RenderSection) (Object) this).getCompiled();
		if (compiled != afterburner$compiledSeen) {
			afterburner$compiledSeen = compiled;
			byte[] empty = afterburner$empty;
			if (empty == null) afterburner$empty = empty = new byte[ChunkBatcher.LAYERS.size()];
			else Arrays.fill(empty, AFTERBURNER$UNKNOWN);
		}
		byte[] empty = afterburner$empty;
		if (empty == null || layer < 0 || layer >= empty.length) return compiled.isEmpty(ChunkBatcher.LAYERS.get(layer));
		byte cached = empty[layer];
		if (cached != AFTERBURNER$UNKNOWN) return cached == AFTERBURNER$EMPTY;
		boolean isEmpty = compiled.isEmpty(ChunkBatcher.LAYERS.get(layer));
		empty[layer] = isEmpty ? AFTERBURNER$EMPTY : AFTERBURNER$PRESENT;
		return isEmpty;
	}
}
