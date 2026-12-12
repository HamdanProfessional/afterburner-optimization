package com.afterburner.mixin.ai;

import com.afterburner.ai.MemoryReq;
import net.minecraft.world.entity.ai.behavior.OneShot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(OneShot.class)
public abstract class OneShotReqMixin implements MemoryReq.Holder {
	@Unique
	private MemoryReq afterburner$req;

	@Override
	public MemoryReq afterburner$req() {
		return afterburner$req;
	}

	@Override
	public void afterburner$setReq(MemoryReq req) {
		afterburner$req = req;
	}
}
