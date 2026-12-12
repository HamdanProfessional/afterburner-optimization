package com.afterburner.client.mixin.render;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.EngineLightSource;
import com.afterburner.client.render.LightMemo;
import com.afterburner.client.render.LightRefs;
import it.unimi.dsi.fastutil.longs.Long2FloatLinkedOpenHashMap;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

@Mixin(BlockModelLighter.Cache.class)
public class LightMemoMixin implements LightMemo {
	@Unique
	private static final int SIZE = 18;

	@Shadow
	private boolean enabled;
	@Shadow
	@Final
	private LightCoordsUtil.BrightnessGetter cachedBrightnessGetter;

	@Unique
	private final int[] afterburner$light = new int[SIZE * SIZE * SIZE], afterburner$lightAt = new int[SIZE * SIZE * SIZE];
	@Unique
	private final float[] afterburner$shade = new float[SIZE * SIZE * SIZE];
	@Unique
	private final int[] afterburner$shadeAt = new int[SIZE * SIZE * SIZE];
	@Unique
	private int afterburner$stamp;
	@Unique
	private boolean afterburner$anchored;
	@Unique
	private int afterburner$minX, afterburner$minY, afterburner$minZ;
	@Unique
	private LightCoordsUtil.@Nullable BrightnessGetter afterburner$getter;
	@Unique
	private long afterburner$lookups, afterburner$remembered, afterburner$checked, afterburner$wrong;
	@Unique
	private @Nullable LightRefs afterburner$refs;
	@Unique
	private @Nullable EngineLightSource afterburner$source;
	@Unique
	private boolean afterburner$refsOn;
	@Unique
	private long afterburner$refReads, afterburner$refChecked, afterburner$refWrong, afterburner$races;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterburner$register(CallbackInfo ci) {
		ALL.add(this);
	}

	@Override
	public void afterburner$anchor(SectionPos section, LevelLightEngine engine) {
		if (++afterburner$stamp == 0) {
			Arrays.fill(afterburner$lightAt, 0);
			Arrays.fill(afterburner$shadeAt, 0);
			afterburner$stamp = 1;
		}
		afterburner$minX = section.minBlockX() - 1;
		afterburner$minY = section.minBlockY() - 1;
		afterburner$minZ = section.minBlockZ() - 1;
		if (afterburner$getter == null) afterburner$getter = this::afterburner$packedBrightness;
		afterburner$anchored = true;
		afterburner$refsOn = false;
		if (Features.LIGHT_REFS.active() && !MixinFailures.failed(Features.LIGHT_REFS)) {
			if (afterburner$refs == null) {
				afterburner$refs = new LightRefs();
				afterburner$source = new EngineLightSource();
			}
			if (afterburner$source.pin(engine)) {
				afterburner$refs.begin(afterburner$source, section.x(), section.y(), section.z());
				afterburner$refsOn = true;
			}
		}
	}

	@Inject(method = "disable", at = @At("HEAD"))
	private void afterburner$unanchor(CallbackInfo ci) {
		afterburner$anchored = false;
		if (afterburner$refsOn) {
			afterburner$refsOn = false;
			afterburner$refs.end();
		}
	}

	@Unique
	private int afterburner$index(int x, int y, int z) {
		x -= afterburner$minX;
		y -= afterburner$minY;
		z -= afterburner$minZ;
		return x >= 0 && x < SIZE && y >= 0 && y < SIZE && z >= 0 && z < SIZE ? (y * SIZE + z) * SIZE + x : -1;
	}

	@ModifyArg(method = "getLightCoords", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/LightCoordsUtil;getLightCoords(Lnet/minecraft/util/LightCoordsUtil$BrightnessGetter;Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I"), index = 0)
	private LightCoordsUtil.BrightnessGetter afterburner$rememberedLight(LightCoordsUtil.BrightnessGetter getter) {
		return enabled && afterburner$anchored && afterburner$getter != null ? afterburner$getter : getter;
	}

	@Unique
	private int afterburner$packedBrightness(BlockAndLightGetter level, BlockPos pos) {
		int i = afterburner$index(pos.getX(), pos.getY(), pos.getZ());
		if (i < 0) return cachedBrightnessGetter.packedBrightness(level, pos);
		afterburner$lookups++;
		if (afterburner$lightAt[i] == afterburner$stamp) {
			afterburner$remembered++;
			int light = afterburner$light[i];
			if (CHECK) {
				afterburner$checked++;
				boolean before = !afterburner$refsOn || afterburner$source.stillVisible();
				int now = LightCoordsUtil.BrightnessGetter.DEFAULT.packedBrightness(level, pos);
				if (now != light) {
					if (!(before && (!afterburner$refsOn || afterburner$source.stillVisible()))) {
						afterburner$races++;
					} else if (++afterburner$wrong <= 20) {
						Afterburner.LOGGER.error("Smooth lighting check failed at {}: remembered {}, now {}", pos.immutable(), light, now);
					}
				}
			}
			return light;
		}
		int light = afterburner$refsOn ? afterburner$fromRefs(level, pos) : LightCoordsUtil.BrightnessGetter.DEFAULT.packedBrightness(level, pos);
		afterburner$light[i] = light;
		afterburner$lightAt[i] = afterburner$stamp;
		return light;
	}

	@Unique
	private int afterburner$fromRefs(BlockAndLightGetter level, BlockPos pos) {
		int light = afterburner$refs.read(pos.getX(), pos.getY(), pos.getZ());
		if (light < 0) return LightCoordsUtil.BrightnessGetter.DEFAULT.packedBrightness(level, pos);
		afterburner$refReads++;
		if (CHECK) {
			afterburner$refChecked++;
			boolean before = afterburner$source.stillVisible();
			int now = LightCoordsUtil.BrightnessGetter.DEFAULT.packedBrightness(level, pos);
			if (now != light) {
				if (!(before && afterburner$source.stillVisible())) {
					afterburner$races++;
				} else if (++afterburner$refWrong <= 20) {
					Afterburner.LOGGER.error("Light references check failed at {}: references {}, live {}", pos.immutable(), light, now);
				}
			}
		}
		return light;
	}

	@Redirect(method = "getShadeBrightness", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/Long2FloatLinkedOpenHashMap;get(J)F"))
	private float afterburner$rememberedShade(Long2FloatLinkedOpenHashMap cache, long key) {
		if (afterburner$anchored) {
			int i = afterburner$index(BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key));
			if (i >= 0) return afterburner$shadeAt[i] == afterburner$stamp ? afterburner$shade[i] : Float.NaN;
		}
		return cache.get(key);
	}

	@Redirect(method = "getShadeBrightness", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getShadeBrightness(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
	private float afterburner$shade(BlockState state, BlockGetter level, BlockPos pos) {
		float shade = state.getShadeBrightness(level, pos);
		if (enabled && afterburner$anchored) {
			int i = afterburner$index(pos.getX(), pos.getY(), pos.getZ());
			if (i >= 0) {
				afterburner$shade[i] = shade;
				afterburner$shadeAt[i] = afterburner$stamp;
			}
		}
		return shade;
	}

	@Override
	public long[] afterburner$stats() {
		return new long[] {afterburner$lookups, afterburner$remembered, afterburner$checked, afterburner$wrong,
				afterburner$refReads, afterburner$refChecked, afterburner$refWrong, afterburner$races};
	}

	@Override
	public void afterburner$resetStats() {
		afterburner$lookups = afterburner$remembered = afterburner$checked = afterburner$wrong = 0;
		afterburner$refReads = afterburner$refChecked = afterburner$refWrong = afterburner$races = 0;
	}
}
