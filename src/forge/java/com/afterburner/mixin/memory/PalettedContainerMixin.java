package com.afterburner.mixin.memory;

import com.afterburner.memory.SectionLocks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin {
	@Unique
	private volatile @Nullable Object afterburner$user;

	@WrapOperation(method = "<init>*", at = @At(value = "NEW", target = "net/minecraft/util/ThreadingDetector"))
	private @Nullable ThreadingDetector afterburner$noDetector(String name, Operation<ThreadingDetector> original) {
		return null;
	}

	@Overwrite
	public void acquire() {
		SectionLocks.acquire((PalettedContainer<?>) (Object) this);
	}

	@Overwrite
	public void release() {
		SectionLocks.release((PalettedContainer<?>) (Object) this);
	}
}
