package com.afterburner.mixin.entity;

import com.afterburner.util.PlainRandom;
import java.util.Random;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
public abstract class EntityRandomMixin {
	@Redirect(method = "<init>", at = @At(value = "NEW", target = "java/util/Random"))
	private static Random ab$plain() {
		return new PlainRandom();
	}
}
