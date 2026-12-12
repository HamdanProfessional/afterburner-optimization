package com.afterburner.mixin.memory;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.memory.LeanStates;
import com.google.common.collect.ImmutableList;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StateDefinition.class)
public abstract class LeanStatesMixin {
	@Shadow
	@Final
	private ImmutableList<?> states;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterburner$share(CallbackInfo ci) {
		if (MixinFailures.failed(Features.LEAN_STATES)) return;
		LeanStates.share(this.states);
	}
}
