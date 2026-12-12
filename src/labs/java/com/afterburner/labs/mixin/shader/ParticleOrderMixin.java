package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackToggles;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SubmitNodeCollection.class)
public class ParticleOrderMixin {
	@WrapMethod(method = "submitQuadParticleGroup")
	private void afterburner$particleOrder(QuadParticleRenderState particles, Operation<Void> original) {
		PackToggles.Particles order = Shaderpacks.particleOrder();
		if (order != PackToggles.Particles.BEFORE && order != PackToggles.Particles.AFTER) {
			original.call(particles);
			return;
		}
		SubmitNodeCollection self = (SubmitNodeCollection) (Object) this;
		var phase = order == PackToggles.Particles.BEFORE ? self.solid : self.afterTerrain;
		phase.submit(new QuadParticleFeatureRenderer.Submit(particles, false));
		phase.submit(new QuadParticleFeatureRenderer.Submit(particles, true));
	}
}
