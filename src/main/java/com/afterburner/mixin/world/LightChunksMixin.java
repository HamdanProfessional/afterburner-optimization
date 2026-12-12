package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.DevCounters;
import com.afterburner.Features;
import com.afterburner.entity.SectionCounts;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(World.class)
public abstract class LightChunksMixin {
	@Unique
	private static final boolean ab$ENABLED = Features.FAST_LIGHT.enabled();

	@Unique
	private Chunk[] ab$lightChunks;
	@Unique
	private int ab$lightLooked;
	@Unique
	private int ab$lightCx, ab$lightCz;
	@Unique
	private boolean ab$lightOn;
	@Unique
	private int ab$lightDepth;
	@Unique
	private long ab$lightStarted;

	@ModifyVariable(method = "checkLightFor", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private BlockPos ab$lightStart(BlockPos pos) {
		if (DevCounters.ON && ab$lightDepth++ == 0) ab$lightStarted = System.nanoTime();
		ab$lightOn = ab$ENABLED && SectionCounts.plainWorld((World) (Object) this);
		if (ab$lightOn) {
			if (ab$lightChunks == null) ab$lightChunks = new Chunk[25];
			ab$lightCx = pos.getX() >> 4;
			ab$lightCz = pos.getZ() >> 4;
			ab$lightLooked = 0;
		}
		return pos;
	}

	@ModifyReturnValue(method = "checkLightFor", at = @At("RETURN"), require = 0)
	private boolean ab$lightEnd(boolean result) {
		if (ab$lightChunks != null) java.util.Arrays.fill(ab$lightChunks, null);
		ab$lightLooked = 0;
		if (DevCounters.ON && --ab$lightDepth == 0) {
			DevCounters.LIGHT_UPDATES.increment();
			DevCounters.LIGHT_NANOS.add(System.nanoTime() - ab$lightStarted);
		}
		return result;
	}

	@Unique
	private Chunk ab$chunk(int cx, int cz) {
		int dx = cx - ab$lightCx + 2, dz = cz - ab$lightCz + 2;
		if (dx < 0 || dz < 0 || dx > 4 || dz > 4) return ((World) (Object) this).getChunkProvider().getLoadedChunk(cx, cz);
		int slot = dx * 5 + dz;
		if ((ab$lightLooked & 1 << slot) != 0) return ab$lightChunks[slot];
		Chunk chunk = ((World) (Object) this).getChunkProvider().getLoadedChunk(cx, cz);
		ab$lightChunks[slot] = chunk;
		ab$lightLooked |= 1 << slot;
		return chunk;
	}

	@Unique
	private Chunk ab$chunkAt(BlockPos pos) {
		if (!ab$lightOn) return null;
		int x = pos.getX(), y = pos.getY(), z = pos.getZ();
		if (y < 0 || y >= 256 || x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000) return null;
		return ab$chunk(x >> 4, z >> 4);
	}

	@Redirect(method = {"checkLightFor", "getRawLight"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;getLightFor(Lnet/minecraft/world/EnumSkyBlock;Lnet/minecraft/util/math/BlockPos;)I"), require = 0)
	private int ab$getLight(World self, EnumSkyBlock type, BlockPos pos) {
		Chunk chunk = ab$chunkAt(pos);
		if (chunk == null) return self.getLightFor(type, pos);
		int light = chunk.getLightFor(type, pos);
		if (Checks.LIGHT.on) {
			int fresh = self.getLightFor(type, pos);
			Checks.LIGHT.count(fresh == light, type + " light at " + pos + ": " + light + ", game " + fresh);
		}
		return light;
	}

	@Redirect(method = "checkLightFor", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;setLightFor(Lnet/minecraft/world/EnumSkyBlock;Lnet/minecraft/util/math/BlockPos;I)V"), require = 0)
	private void ab$setLight(World self, EnumSkyBlock type, BlockPos pos, int value) {
		Chunk chunk = ab$chunkAt(pos);
		if (chunk == null) {
			self.setLightFor(type, pos, value);
			return;
		}
		chunk.setLightFor(type, pos, value);
		self.notifyLightSet(pos);
	}

	@Redirect(method = {"checkLightFor", "getRawLight"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/state/IBlockState;"), require = 0)
	private IBlockState ab$state(World self, BlockPos pos) {
		Chunk chunk = ab$chunkAt(pos);
		if (chunk == null) return self.getBlockState(pos);
		IBlockState state = chunk.getBlockState(pos);
		if (Checks.LIGHT.on) {
			IBlockState fresh = self.getBlockState(pos);
			Checks.LIGHT.count(fresh == state, "block at " + pos + ": " + state + ", game " + fresh);
		}
		return state;
	}

	@Redirect(method = "getRawLight", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;canSeeSky(Lnet/minecraft/util/math/BlockPos;)Z"), require = 0)
	private boolean ab$sky(World self, BlockPos pos) {
		Chunk chunk = ab$chunkAt(pos);
		if (chunk == null) return self.canSeeSky(pos);
		boolean sky = chunk.canSeeSky(pos);
		if (Checks.LIGHT.on) {
			boolean fresh = self.canSeeSky(pos);
			Checks.LIGHT.count(fresh == sky, "sky at " + pos + ": " + sky + ", game " + fresh);
		}
		return sky;
	}
}
