package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.CollisionCheck;
import com.afterburner.collision.CollisionChunks;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import com.afterburner.collision.CollisionKinds;
import com.afterburner.collision.FluidMemo;
import com.afterburner.entity.EpChecks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.fluids.FluidType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(EntityFluidInteraction.class)
public abstract class FluidIdleMixin {
	@Shadow
	@Final
	private List<?> fluidTrackers;
	@Shadow
	@Final
	private Reference2ObjectMap<?, ?> fluidTrackersByType;
	@Shadow
	@Final
	private Reference2ObjectMap<?, ?> currentAccumulators;
	@Shadow
	@Final
	private Reference2ObjectMap<?, ?> currentAccumulatorsByType;
	@Shadow
	private boolean isInFluid;
	@Shadow
	private FluidType eyeFluid;
	@Unique
	private boolean afterburner$expectedIdle;
	@Unique
	private FluidMemo.@Nullable Kept afterburner$kept;
	@Unique
	private FluidMemo.@Nullable Kept afterburner$pending;

	@Unique
	private boolean afterburner$clean() {
		return !isInFluid && fluidTrackers.isEmpty() && fluidTrackersByType.isEmpty() && currentAccumulators.isEmpty()
				&& currentAccumulatorsByType.isEmpty() && eyeFluid == ForgeMod.EMPTY_TYPE.get();
	}

	@Inject(method = "update(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
	private void afterburner$skipWhenIdle(Entity entity, boolean unused, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		afterburner$expectedIdle = false;
		afterburner$pending = null;
		if (!afterburner$clean()) return;
		Level level = entity.level();
		if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread()) return;
		AABB box = entity.getFluidInteractionBox();
		if (box == null) return;
		int minX = Mth.floor(box.minX) - 1, maxX = Mth.ceil(box.maxX);
		int minY = Mth.floor(box.minY), maxY = Mth.ceil(box.maxY) - 1;
		int minZ = Mth.floor(box.minZ) - 1, maxZ = Mth.ceil(box.maxZ);
		int chunkX = minX >> 4, chunkZ = minZ >> 4;
		if (chunkX != maxX >> 4 || chunkZ != maxZ >> 4) return;
		LevelChunk chunk = CollisionChunks.known(server, chunkX, chunkZ);
		if (chunk == null) {
			chunk = server.getChunkSource().getChunkNow(chunkX, chunkZ);
			if (chunk == null) return;
			CollisionChunks.remember(server, chunkX, chunkZ, chunk);
		}
		LevelChunkSection[] sections = chunk.getSections();
		boolean anyFluid = false;
		for (int sy = minY >> 4, last = maxY >> 4; sy <= last; sy++) {
			int index = chunk.getSectionIndexFromSectionY(sy);
			if (index >= 0 && index < sections.length && sections[index].hasFluid()) {
				anyFluid = true;
				break;
			}
		}
		if (anyFluid) {
			if (!Features.FLUID_MEMO.enabled()) return;
			FluidMemo.Kept kept = afterburner$kept;
			if (EpChecks.CHECK) EpChecks.FLUID_SECTIONS.incrementAndGet();
			if (kept == null || !FluidMemo.matches(kept, chunk, box, sections)) {
				afterburner$pending = FluidMemo.of(chunk, box, sections);
				return;
			}
			if (EpChecks.CHECK) EpChecks.FLUID_SKIPPED.incrementAndGet();
		}
		if (CollisionCheck.ENABLED) {
			afterburner$expectedIdle = true;
			return;
		}
		cir.setReturnValue(false);
	}

	@ModifyReturnValue(method = "update(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("RETURN"))
	private boolean afterburner$checkIdle(boolean found, @Local(argsOnly = true) Entity entity) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return found;
		FluidMemo.Kept pending = afterburner$pending;
		if (pending != null) {
			afterburner$pending = null;
			afterburner$kept = !found && afterburner$clean() && FluidMemo.boxHasNoFluid(pending, entity) ? pending : null;
		}
		if (!afterburner$expectedIdle) return found;
		afterburner$expectedIdle = false;
		CollisionCheck.result("fluid idle", !found && afterburner$clean(), "the fluid check found something where none was expected, at " + entity.position());
		return found;
	}
}
