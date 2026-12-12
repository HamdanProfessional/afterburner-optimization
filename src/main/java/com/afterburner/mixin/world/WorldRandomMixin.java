package com.afterburner.mixin.world;

import com.afterburner.util.PlainRandom;
import java.util.Random;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(World.class)
public abstract class WorldRandomMixin {
	@Redirect(method = "<init>", at = @At(value = "NEW", target = "java/util/Random"))
	private static Random ab$plain() {
		return new PlainRandom();
	}
}
