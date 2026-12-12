package com.afterburner.mixin.collision;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.collision.CollisionCheck;
import com.afterburner.collision.CollisionChunks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.world.entity.EntityFluidInteraction.class)
public abstract class FluidIdleMixin {
	@Unique
	private static boolean afterburner$idle(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
		if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread()) return false;
		int chunkX = minX >> 4, chunkZ = minZ >> 4;
		if (chunkX != maxX >> 4 || chunkZ != maxZ >> 4) return false;
		LevelChunk chunk = CollisionChunks.known(server, chunkX, chunkZ);
		if (chunk == null) {
			chunk = server.getChunkSource().getChunkNow(chunkX, chunkZ);
			if (chunk == null) return false;
			CollisionChunks.remember(server, chunkX, chunkZ, chunk);
		}
		LevelChunkSection[] sections = chunk.getSections();
		for (int sy = minY >> 4, last = maxY >> 4; sy <= last; sy++) {
			int index = chunk.getSectionIndexFromSectionY(sy);
			if (index >= 0 && index < sections.length && sections[index].hasFluid()) return false;
		}
		return true;
	}

	@Inject(method = "hasFluidAndLoaded", at = @At("HEAD"), cancellable = true)
	private static void afterburner$skipWhenIdle(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
			CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS) || CollisionCheck.ENABLED) return;
		if (afterburner$idle(level, minX, minY, minZ, maxX, maxY, maxZ)) cir.setReturnValue(false);
	}

	@Inject(method = "hasFluidAndLoaded", at = @At("RETURN"))
	private static void afterburner$checkIdle(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
			CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS) || !CollisionCheck.ENABLED) return;
		if (afterburner$idle(level, minX, minY, minZ, maxX, maxY, maxZ)) {
			CollisionCheck.result("fluid idle", !cir.getReturnValue(), "the fluid check found fluid where none was expected, at " + minX + " " + minY + " " + minZ);
		}
	}
}
