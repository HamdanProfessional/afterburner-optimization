package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.entity.SectionCounts;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(World.class)
public abstract class CollisionEntitiesMixin {
	@WrapOperation(method = "getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/World;getEntitiesWithinAABBExcludingEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;"))
	private List<Entity> ab$noColliders(World world, Entity mover, AxisAlignedBB box, Operation<List<Entity>> original) {
		if (mover != null && SectionCounts.plainWorld(world) && !SectionCounts.collidesWithOthers(mover)
				&& SectionCounts.count(world, box, SectionCounts.COLLIDES, 1, false) == 0) {
			if (Checks.SECTIONS.on) {
				List<Entity> game = original.call(world, mover, box);
				Checks.SECTIONS.count(!ab$wouldAdd(mover, box.grow(-0.25D), game), "collision list for " + mover + " found " + game);
				return game;
			}
			return new ArrayList<>();
		}
		return original.call(world, mover, box);
	}

	@org.spongepowered.asm.mixin.Unique
	private static boolean ab$wouldAdd(Entity mover, AxisAlignedBB box, List<Entity> list) {
		for (Entity entity : list) {
			if (mover.isRidingSameEntity(entity)) continue;
			AxisAlignedBB own = entity.getCollisionBoundingBox();
			if (own != null && own.intersects(box)) return true;
			AxisAlignedBB with = mover.getCollisionBox(entity);
			if (with != null && with.intersects(box)) return true;
		}
		return false;
	}
}
