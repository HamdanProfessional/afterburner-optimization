package com.afterburner.mixin.forge;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.event.Listened;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CommonHooks.class)
public abstract class QuietEventsHooksMixin {
	@Inject(method = "onVanillaGameEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$gameEvent(Level level, Holder<GameEvent> vanillaEvent, Vec3 pos, GameEvent.Context context, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.GAME_EVENT)) cir.setReturnValue(true);
	}

	@Inject(method = "onEntityEnterSection", at = @At("HEAD"), cancellable = true)
	private static void afterburner$enterSection(Entity entity, long packedOldPos, long packedNewPos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.ENTER_SECTION)) ci.cancel();
	}
}
