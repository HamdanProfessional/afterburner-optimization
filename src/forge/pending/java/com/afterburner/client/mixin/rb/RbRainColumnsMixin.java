package com.afterburner.client.mixin.rb;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.CheckCounter;
import com.afterburner.client.render.ParticleCulling;
import com.afterburner.client.render.RainColumns;
import com.afterburner.client.render.ShadowCells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public abstract class RbRainColumnsMixin {
	@Unique
	private static final boolean afterburner$CHECK = Boolean.getBoolean("afterburner.checkRainColumns");
	@Unique
	private static final CheckCounter afterburner$COUNTER = new CheckCounter("rainColumns");
	@Unique
	private static final RainColumns afterburner$COLUMNS = new RainColumns();
	@Unique
	private static boolean afterburner$on;

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void afterburner$begin(Level level, int ticks, float partialTicks, Vec3 cameraPos, WeatherRenderState renderState, CallbackInfo ci) {
		afterburner$on = !MixinFailures.failed(Features.RAIN_COLUMN_CACHE) && !MixinFailures.failed(Features.FAST_PARTICLES);
		if (afterburner$on) afterburner$COLUMNS.prepare(level, Mth.floor(cameraPos.y), ParticleCulling.lightEpoch, ShadowCells.blockEpoch);
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
	private int afterburner$height(Level level, Heightmap.Types type, int x, int z, Operation<Integer> original) {
		if (!afterburner$on || type != Heightmap.Types.MOTION_BLOCKING) return original.call(level, type, x, z);
		int i = afterburner$COLUMNS.slot(x, z);
		if (afterburner$COLUMNS.hasHeight(i)) {
			int kept = afterburner$COLUMNS.height(i);
			if (afterburner$CHECK) {
				int game = original.call(level, type, x, z);
				if (game == kept) afterburner$COUNTER.same();
				else afterburner$COUNTER.differs(() -> "height at " + x + "," + z + ": kept " + kept + ", game " + game);
				return game;
			}
			return kept;
		}
		int v = original.call(level, type, x, z);
		afterburner$COLUMNS.putHeight(i, v);
		return v;
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;getPrecipitationAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation afterburner$precipitation(WeatherEffectRenderer self, Level level, BlockPos pos, Operation<Biome.Precipitation> original) {
		if (!afterburner$on || pos.getY() != afterburner$COLUMNS.cameraY()) return original.call(self, level, pos);
		int x = pos.getX(), z = pos.getZ();
		int i = afterburner$COLUMNS.slot(x, z);
		if (afterburner$COLUMNS.hasPrecip(i)) {
			Biome.Precipitation kept = Biome.Precipitation.values()[afterburner$COLUMNS.precip(i)];
			if (afterburner$CHECK) {
				Biome.Precipitation game = original.call(self, level, pos);
				if (game == kept) afterburner$COUNTER.same();
				else afterburner$COUNTER.differs(() -> "precipitation at " + x + "," + z + ": kept " + kept + ", game " + game);
				return game;
			}
			return kept;
		}
		Biome.Precipitation v = original.call(self, level, pos);
		afterburner$COLUMNS.putPrecip(i, v.ordinal());
		return v;
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I"))
	private int afterburner$light(BlockAndTintGetter level, BlockPos pos, Operation<Integer> original) {
		if (!afterburner$on) return original.call(level, pos);
		int x = pos.getX(), y = pos.getY(), z = pos.getZ();
		int i = afterburner$COLUMNS.slot(x, z);
		if (afterburner$COLUMNS.hasLight(i, y)) {
			int kept = afterburner$COLUMNS.light(i);
			if (afterburner$CHECK) {
				int game = original.call(level, pos);
				if (game == kept) afterburner$COUNTER.same();
				else afterburner$COUNTER.differs(() -> "light at " + x + "," + y + "," + z + ": kept " + kept + ", game " + game);
				return game;
			}
			return kept;
		}
		int v = original.call(level, pos);
		afterburner$COLUMNS.putLight(i, y, v);
		return v;
	}
}
