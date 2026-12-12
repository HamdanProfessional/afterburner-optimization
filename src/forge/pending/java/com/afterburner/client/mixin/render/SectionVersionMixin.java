package com.afterburner.client.mixin.render;

import com.afterburner.client.render.SectionSnapshots;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PalettedContainer.class)
public abstract class SectionVersionMixin implements SectionSnapshots.Copied {
	@Unique
	private int afterburner$changes;
	@Unique
	private SectionSnapshots.Holder afterburner$holder;

	@Inject(method = "getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("HEAD"))
	private void afterburner$countGetAndSet(int index, Object value, CallbackInfoReturnable<Object> cir) {
		afterburner$changes++;
	}

	@Inject(method = "set(ILjava/lang/Object;)V", at = @At("HEAD"))
	private void afterburner$countSet(int index, Object value, CallbackInfo ci) {
		afterburner$changes++;
	}

	@Inject(method = "read", at = @At("HEAD"))
	private void afterburner$countRead(FriendlyByteBuf buffer, CallbackInfo ci) {
		afterburner$changes++;
	}

	@Override
	public int afterburner$changes() {
		return afterburner$changes;
	}

	@Override
	public SectionSnapshots.Holder afterburner$holder() {
		return afterburner$holder;
	}

	@Override
	public void afterburner$holder(SectionSnapshots.Holder holder) {
		afterburner$holder = holder;
	}
}
