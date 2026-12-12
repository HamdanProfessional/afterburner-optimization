package com.afterburner.mixin.saves;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Iterator;
import java.util.List;

@Mixin(TicketStorage.class)
public abstract class TaTicketStorageMixin {
	@Shadow
	@Final
	private Long2ObjectOpenHashMap<List<Ticket>> tickets;
	@Unique
	private boolean afterburner$purged;
	@Unique
	private boolean afterburner$removedSaved;

	@WrapWithCondition(method = "addTicket(JLnet/minecraft/server/level/Ticket;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage;setDirty()V"))
	private boolean afterburner$addDirty(TicketStorage self, @Local(argsOnly = true) Ticket ticket) {
		return MixinFailures.failed(Features.QUIET_TICKETS) || ticket.getType().persist();
	}

	@WrapWithCondition(method = "removeTicket(JLnet/minecraft/server/level/Ticket;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage;setDirty()V"))
	private boolean afterburner$removeDirty(TicketStorage self, @Local(argsOnly = true) Ticket ticket) {
		return MixinFailures.failed(Features.QUIET_TICKETS) || ticket.getType().persist();
	}

	@WrapWithCondition(method = "removeTicketIf", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;remove()V", ordinal = 0))
	private boolean afterburner$noteRemoved(Iterator<Ticket> iterator, @Local Ticket ticket) {
		if (ticket.getType().persist()) afterburner$removedSaved = true;
		return true;
	}

	@WrapWithCondition(method = "removeTicketIf", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage;setDirty()V"))
	private boolean afterburner$removeIfDirty(TicketStorage self) {
		boolean saved = afterburner$removedSaved;
		afterburner$removedSaved = false;
		return MixinFailures.failed(Features.QUIET_TICKETS) || saved;
	}

	@WrapWithCondition(method = "purgeStaleTickets", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage;setDirty()V"))
	private boolean afterburner$onlyIfCountdown(TicketStorage self) {
		if (MixinFailures.failed(Features.QUIET_TICKETS) || !afterburner$purged || afterburner$countsDown()) {
			afterburner$purged = true;
			return true;
		}
		return false;
	}

	@Unique
	private boolean afterburner$countsDown() {
		for (Long2ObjectMap.Entry<List<Ticket>> entry : Long2ObjectMaps.fastIterable(tickets)) {
			for (Ticket ticket : entry.getValue()) {
				if (ticket.getType().persist() && ticket.getType().hasTimeout()) return true;
			}
		}
		return false;
	}
}
