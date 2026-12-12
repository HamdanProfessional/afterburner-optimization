package com.afterburner.client.mixin.particle;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleAccessor {
	@Accessor("xo")
	double afterburner$xo();

	@Accessor("yo")
	double afterburner$yo();

	@Accessor("zo")
	double afterburner$zo();
}
