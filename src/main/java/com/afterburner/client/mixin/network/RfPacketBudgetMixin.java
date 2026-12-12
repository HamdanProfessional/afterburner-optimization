package com.afterburner.client.mixin.network;

import com.afterburner.client.perf.FrameBudget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketProcessor.class)
public class RfPacketBudgetMixin {
	@Unique
	private static final FrameBudget afterburner$budget = new FrameBudget(5_000_000L, 16, 10);
	@Unique
	private boolean afterburner$on;
	@Unique
	private boolean afterburner$backlog;

	@Inject(method = "processQueuedPackets", at = @At("HEAD"))
	private void afterburner$begin(CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		afterburner$backlog = false;
		afterburner$on = mc != null && mc.packetProcessor() == (Object) this && mc.level != null && mc.player != null
				&& !(mc.gui.screen() instanceof LevelLoadingScreen);
		if (afterburner$on) afterburner$budget.begin(System.nanoTime());
	}

	@WrapOperation(method = "processQueuedPackets", at = @At(value = "INVOKE", target = "Ljava/util/Queue;isEmpty()Z"))
	private boolean afterburner$stop(Queue<?> queue, Operation<Boolean> original) {
		if (original.call(queue)) return true;
		if (!afterburner$on || afterburner$budget.allow(System.nanoTime())) return false;
		if (queue.peek() instanceof RfPacketEntryAccessor entry) {
			Packet<?> packet = entry.afterburner$packet();
			if (packet instanceof ClientboundDisconnectPacket || packet instanceof ClientboundKeepAlivePacket || packet instanceof ClientboundPingPacket) {
				return false;
			}
		}
		afterburner$backlog = true;
		return true;
	}

	@Inject(method = "processQueuedPackets", at = @At("RETURN"))
	private void afterburner$end(CallbackInfo ci) {
		if (afterburner$on) afterburner$budget.end(afterburner$backlog);
	}
}
