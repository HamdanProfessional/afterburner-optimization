package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.SlowLinks;
import io.netty.channel.Channel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
public abstract class SlowLinkPacingMixin {
	@Unique
	private static final int MOST_UNANSWERED = 2;
	@Unique
	private static final long MOST_HELD_MILLIS = 4000;
	@Shadow
	private int unacknowledgedBatches;
	@Unique
	private long afterburner$heldSince;
	@Unique
	private long afterburner$lastCall;
	@Unique
	private int afterburner$batchesBefore;

	@Inject(method = "sendNextChunks", at = @At("TAIL"))
	private void afterburner$sent(ServerPlayer player, CallbackInfo ci) {
		if (this.unacknowledgedBatches > this.afterburner$batchesBefore) this.afterburner$heldSince = 0L;
	}

	@Inject(method = "sendNextChunks", at = @At("HEAD"), cancellable = true)
	private void afterburner$pace(ServerPlayer player, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SLOW_LINK_PACING)) return;
		this.afterburner$batchesBefore = this.unacknowledgedBatches;
		long previous = this.afterburner$lastCall;
		this.afterburner$lastCall = System.nanoTime();
		Channel channel = player.connection.getConnection().channel();
		if (!SlowLinks.slow(channel) || channel.isWritable() && this.unacknowledgedBatches < MOST_UNANSWERED) {
			this.afterburner$heldSince = 0L;
			return;
		}
		long now = System.nanoTime();
		if (this.afterburner$lastCall - previous > 500_000_000L) this.afterburner$heldSince = 0L;
		if (this.afterburner$heldSince == 0L) this.afterburner$heldSince = now;
		if (now - this.afterburner$heldSince < MOST_HELD_MILLIS * 1_000_000L) {
			ci.cancel();
		} else {
			this.afterburner$heldSince = 0L;
		}
	}
}
