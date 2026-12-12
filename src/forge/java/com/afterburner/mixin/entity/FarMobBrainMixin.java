package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.FarMobs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Brain.class)
public abstract class FarMobBrainMixin<E extends LivingEntity> {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void afterburner$thinkLessOften(ServerLevel level, E body, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAR_MOB_AI)) return;
		if (body instanceof Mob mob && FarMobs.skip(mob)) ci.cancel();
	}
}
