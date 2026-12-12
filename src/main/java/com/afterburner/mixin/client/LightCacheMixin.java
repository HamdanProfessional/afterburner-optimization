package com.afterburner.mixin.client;

import com.afterburner.Checks;
import com.afterburner.client.BuildCache;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.EnumSkyBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkCache.class)
public abstract class LightCacheMixin {
	@Shadow
	private int getLightForExt(EnumSkyBlock type, BlockPos pos) {
		throw new AssertionError();
	}

	@Redirect(method = "getCombinedLight", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/ChunkCache;getLightForExt(Lnet/minecraft/world/EnumSkyBlock;Lnet/minecraft/util/math/BlockPos;)I"), require = 0)
	private int ab$light(ChunkCache self, EnumSkyBlock type, BlockPos pos) {
		BuildCache cache = ((BuildCache.Holder) (Object) this).ab$buildCache();
		if (cache == null) return getLightForExt(type, pos);
		int kept = cache.light(type, pos);
		if (kept >= 0) {
			if (Checks.BUILD_CACHE.on) {
				int fresh = getLightForExt(type, pos);
				Checks.BUILD_CACHE.count(fresh == kept, type + " light at " + pos + ": kept " + kept + ", fresh " + fresh);
			}
			return kept;
		}
		int value = getLightForExt(type, pos);
		cache.keepLight(type, pos, value);
		return value;
	}
}
