package com.afterburner.mixin.saves;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ChunkMap.class)
public abstract class TaEagerCapMixin {
	private static final int CAP = Integer.getInteger("afterburner.eagerSaveCapSize", 2);
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkEagerCap");
	private static long afterburner$calls;
	private static long afterburner$behind;

	@Shadow
	@Final
	private ServerLevel level;
	@Shadow
	@Final
	private LongSet chunksToEagerlySave;
	@Unique
	private int afterburner$cap = 20;

	@Inject(method = "saveChunksEagerly", at = @At("HEAD"))
	private void afterburner$decide(CallbackInfo ci) {
		boolean behind = !MixinFailures.failed(Features.EAGER_SAVE_CAP) && Util.getNanos() >= level.getServer().getNextTickTime();
		afterburner$cap = behind ? CAP : 20;
		if (CHECK && !chunksToEagerlySave.isEmpty()) {
			afterburner$calls++;
			if (behind) afterburner$behind++;
			if (afterburner$calls % 400 == 0) {
				org.slf4j.LoggerFactory.getLogger("afterburner").info("eagerCap: {} calls with chunks waiting, {} while behind, {} chunks waiting now", afterburner$calls, afterburner$behind, chunksToEagerlySave.size());
			}
		}
	}

	@ModifyConstant(method = "saveChunksEagerly", constant = @Constant(intValue = 20))
	private int afterburner$cap(int vanilla) {
		return afterburner$cap;
	}
}
