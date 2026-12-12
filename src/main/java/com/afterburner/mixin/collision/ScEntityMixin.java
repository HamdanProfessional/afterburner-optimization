package com.afterburner.mixin.collision;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.collision.ScCollide;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.Optional;

@Mixin(Entity.class)
public abstract class ScEntityMixin {
	@WrapMethod(method = "collideBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/Level;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;")
	private static Vec3 afterburner$boxCollide(Entity source, Vec3 movement, AABB box, Level level, List<VoxelShape> colliders, Operation<Vec3> original) {
		if (MixinFailures.failed(Features.BOX_COLLIDE) || MixinFailures.failed(Features.FAST_COLLISIONS)) return original.call(source, movement, box, level, colliders);
		Vec3 mine = ScCollide.collide(source, movement, box, level, colliders);
		if (mine == null) return original.call(source, movement, box, level, colliders);
		if (ScCollide.CHECK) {
			Vec3 vanilla = original.call(source, movement, box, level, colliders);
			ScCollide.compare(mine, vanilla, movement, box, source);
			return vanilla;
		}
		return mine;
	}

	@WrapOperation(method = "checkSupportingBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;findSupportingBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/Optional;"))
	private Optional<BlockPos> afterburner$support(Level level, Entity source, AABB box, Operation<Optional<BlockPos>> original) {
		if (MixinFailures.failed(Features.BOX_COLLIDE) || MixinFailures.failed(Features.FAST_COLLISIONS)) return original.call(level, source, box);
		Optional<BlockPos> mine = ScCollide.findSupportingBlock(level, source, box);
		if (mine == null) return original.call(level, source, box);
		if (ScCollide.CHECK) {
			Optional<BlockPos> vanilla = original.call(level, source, box);
			ScCollide.compareSupport(mine, vanilla, box, source);
			return vanilla;
		}
		return mine;
	}
}
