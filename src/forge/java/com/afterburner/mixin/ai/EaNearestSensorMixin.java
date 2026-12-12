package com.afterburner.mixin.ai;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.ai.LazyNearest;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;
import net.minecraft.world.entity.ai.sensing.NearestLivingEntitySensor;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.ArrayList;
import java.util.List;

@Mixin(NearestLivingEntitySensor.class)
public abstract class EaNearestSensorMixin {
	@Shadow
	protected abstract int radiusXZ();

	@Shadow
	protected abstract int radiusY();

	@WrapMethod(method = "doTick")
	private void afterburner$scan(ServerLevel level, LivingEntity body, Operation<Void> original) {
		if (MixinFailures.failed(Features.LAZY_NEAREST_SORT)) {
			original.call(level, body);
			return;
		}
		if (LazyNearest.CHECK) LazyNearest.entered();
		AABB box = body.getBoundingBox().inflate(this.radiusXZ(), this.radiusY(), this.radiusXZ());
		List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, box, mob -> mob != body && mob.isAlive());
		if (found.size() > 1 && found instanceof ArrayList<LivingEntity> own) found = new LazyNearest(own, body);
		else if (found.size() > 1) found.sort(java.util.Comparator.comparingDouble(body::distanceToSqr));
		Brain<?> brain = body.getBrain();
		brain.setMemory(MemoryModuleType.NEAREST_LIVING_ENTITIES, found);
		brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES, new NearestVisibleLivingEntities(body, found));
	}
}
