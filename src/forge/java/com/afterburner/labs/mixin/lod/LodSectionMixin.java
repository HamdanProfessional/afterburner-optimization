package com.afterburner.labs.mixin.lod;

import com.afterburner.labs.lod.Lod;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class LodSectionMixin {
	@Shadow
	public abstract BlockPos getOrigin();

	@Inject(method = "setCompiled", at = @At("RETURN"))
	private void afterburner$farTerrainMesh(SectionRenderDispatcher.CompiledSection compiled, CallbackInfo ci) {
		BlockPos origin = getOrigin();
		Lod.sectionChanged(origin.getX() >> 4, origin.getZ() >> 4);
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void afterburner$farTerrainReset(CallbackInfo ci) {
		BlockPos origin = getOrigin();
		Lod.sectionChanged(origin.getX() >> 4, origin.getZ() >> 4);
	}
}
