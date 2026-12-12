package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.RestingItems;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntity.class)
public abstract class RestingItemMixin {
	@Unique
	private RestingItems.@Nullable Cache afterburner$resting;

	@WrapOperation(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"))
	private boolean afterburner$restingCheck(Level level, Entity entity, AABB box, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return original.call(level, entity, box);
		if (!(level instanceof ServerLevel server)) return original.call(level, entity, box);
		RestingItems.Cache cache = afterburner$resting;
		if (cache == null) cache = afterburner$resting = new RestingItems.Cache();
		if (!RestingItems.noBlockCollision(server, (ItemEntity) entity, box, cache)) return false;
		if (!level.getEntityCollisions(entity, box).isEmpty()) return false;
		WorldBorder border = level.getWorldBorder();
		if (!border.isInsideCloseToBorder(entity, box)) return true;
		return !Shapes.joinIsNotEmpty(border.getCollisionShape(), Shapes.create(box), BooleanOp.AND);
	}
}
