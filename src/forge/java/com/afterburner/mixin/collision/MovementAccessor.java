package com.afterburner.mixin.collision;

import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.entity.Entity$Movement")
public interface MovementAccessor {
	@Accessor("from")
	Vec3 afterburner$from();

	@Accessor("to")
	Vec3 afterburner$to();
}
