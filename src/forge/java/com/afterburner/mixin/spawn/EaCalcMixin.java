package com.afterburner.mixin.spawn;

import com.afterburner.spawn.SpawnCensus;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;
import java.util.Map;

@Mixin(LocalMobCapCalculator.class)
public abstract class EaCalcMixin implements SpawnCensus.Bulk {
	@Shadow
	@Final
	private Map<ServerPlayer, ?> playerMobCounts;
	@Shadow
	@Final
	private ChunkMap chunkMap;

	@Shadow
	private native List<ServerPlayer> getPlayersNear(ChunkPos pos);

	@Shadow
	public abstract void addMob(ChunkPos pos, MobCategory category);

	@Override
	public ChunkMap afterburner$chunkMap() {
		return chunkMap;
	}

	@Override
	public void afterburner$addMobs(ChunkPos pos, MobCategory category, int n) {
		if (n <= 0) return;
		addMob(pos, category);
		if (n == 1) return;
		for (ServerPlayer player : getPlayersNear(pos)) {
			((SpawnCensus.Counts) playerMobCounts.get(player)).afterburner$add(category, n - 1);
		}
	}
}
