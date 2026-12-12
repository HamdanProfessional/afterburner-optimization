package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.StructureSearch;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;

@Mixin(ServerChunkCache.class)
public abstract class SearchChunkMixin {
	@Unique
	private static final TicketType<ChunkPos> afterburner$SEARCH = TicketType.create("afterburner_search", Comparator.comparingLong(ChunkPos::toLong));

	@Shadow
	@Final
	private DistanceManager distanceManager;
	@Shadow
	@Final
	private ServerLevel level;

	@Shadow
	public abstract CompletableFuture<ChunkResult<ChunkAccess>> getChunkFuture(int x, int z, ChunkStatus targetStatus, boolean loadOrGenerate);

	@Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
			at = @At("HEAD"), cancellable = true)
	private void afterburner$withoutStoppingTheServer(int x, int z, ChunkStatus targetStatus, boolean loadOrGenerate, CallbackInfoReturnable<ChunkAccess> cir) {
		if (MixinFailures.failed(Features.ASYNC_STRUCTURE_SEARCH)) return;
		if (!StructureSearch.onSearchThread()) return;
		ChunkPos pos = new ChunkPos(x, z);
		int ticketLevel = ChunkLevel.byStatus(targetStatus);
		if (loadOrGenerate) this.level.getServer().submit(() -> this.distanceManager.addTicket(afterburner$SEARCH, pos, ticketLevel, pos)).join();
		ChunkResult<ChunkAccess> result;
		try {
			result = getChunkFuture(x, z, targetStatus, loadOrGenerate).join();
		} finally {
			if (loadOrGenerate) this.level.getServer().execute(() -> this.distanceManager.removeTicket(afterburner$SEARCH, pos, ticketLevel, pos));
		}
		ChunkAccess chunk = result.orElse(null);
		if (chunk == null && loadOrGenerate) throw new IllegalStateException("Chunk not there when requested: " + result.getError());
		cir.setReturnValue(chunk);
	}
}
