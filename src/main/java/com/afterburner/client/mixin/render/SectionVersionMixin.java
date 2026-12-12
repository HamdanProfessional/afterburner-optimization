package com.afterburner.client.mixin.render;

import com.afterburner.client.render.SectionSnapshots;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PalettedContainer.class)
public abstract class SectionVersionMixin implements SectionSnapshots.Copied {
	@Unique
	private int afterburner$changes;
	@Unique
	private SectionSnapshots.Holder afterburner$holder;

	@ModifyVariable(method = "getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("HEAD"), argsOnly = true)
	private int afterburner$countGetAndSet(int index) {
		afterburner$changes++;
		return index;
	}

	@ModifyVariable(method = "set(ILjava/lang/Object;)V", at = @At("HEAD"), argsOnly = true)
	private int afterburner$countSet(int index) {
		afterburner$changes++;
		return index;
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
