package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.CollisionCheck;
import com.afterburner.collision.CollisionChunks;
import com.afterburner.collision.CollisionKinds;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class FluidIdleMixin {
	@Shadow
	protected Object2DoubleMap<TagKey<Fluid>> fluidHeight;
	@Unique
	private @Nullable Vec3 afterburner$idleMotion;

	@Inject(method = "updateFluidHeightAndDoFluidPushing(Lnet/minecraft/tags/TagKey;D)Z", at = @At("HEAD"), cancellable = true)
	private void afterburner$skipWhenIdle(TagKey<Fluid> tag, double strength, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		afterburner$idleMotion = null;
		Entity entity = (Entity) (Object) this;
		if (!(entity.level() instanceof ServerLevel server) || !server.getServer().isSameThread()) return;
		if (entity.touchingUnloadedChunk()) return;
		AABB box = entity.getBoundingBox().deflate(0.001);
		int minX = Mth.floor(box.minX), maxX = Mth.ceil(box.maxX) - 1;
		int minY = Mth.floor(box.minY), maxY = Mth.ceil(box.maxY) - 1;
		int minZ = Mth.floor(box.minZ), maxZ = Mth.ceil(box.maxZ) - 1;
		if (maxX < minX || maxY < minY || maxZ < minZ) return;
		int chunkX = minX >> 4, chunkZ = minZ >> 4;
		if (chunkX != maxX >> 4 || chunkZ != maxZ >> 4) return;
		LevelChunk chunk = CollisionChunks.known(server, chunkX, chunkZ);
		if (chunk == null) {
			chunk = server.getChunkSource().getChunkNow(chunkX, chunkZ);
			if (chunk == null) return;
			CollisionChunks.remember(server, chunkX, chunkZ, chunk);
		}
		LevelChunkSection[] sections = chunk.getSections();
		for (int sy = minY >> 4, last = maxY >> 4; sy <= last; sy++) {
			int index = chunk.getSectionIndexFromSectionY(sy);
			if (index < 0 || index >= sections.length) return;
			if (((CollisionKinds.Section) sections[index]).afterburner$mayHoldFluid()) return;
		}
		if (CollisionCheck.ENABLED) {
			afterburner$idleMotion = entity.getDeltaMovement();
			return;
		}
		fluidHeight.put(tag, 0.0);
		cir.setReturnValue(false);
	}

	@Inject(method = "updateFluidHeightAndDoFluidPushing(Lnet/minecraft/tags/TagKey;D)Z", at = @At("RETURN"))
	private void afterburner$checkIdle(TagKey<Fluid> tag, double strength, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		Vec3 before = afterburner$idleMotion;
		if (before == null) return;
		afterburner$idleMotion = null;
		Entity entity = (Entity) (Object) this;
		boolean same = !cir.getReturnValue() && before.equals(entity.getDeltaMovement()) && fluidHeight.getDouble(tag) == 0.0;
		CollisionCheck.result("fluid idle", same, "the fluid check found or pushed something where nothing was expected, at " + entity.position());
	}
}
