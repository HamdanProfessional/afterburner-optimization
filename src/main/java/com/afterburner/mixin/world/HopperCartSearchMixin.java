package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.entity.SectionCounts;
import com.google.common.base.Predicate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityHopper.class)
public abstract class HopperCartSearchMixin {
	@WrapOperation(method = "getInventoryAtPosition", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;getEntitiesInAABBexcluding(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;Lcom/google/common/base/Predicate;)Ljava/util/List;"))
	private static List<Entity> ab$noCarts(World world, Entity except, AxisAlignedBB box, Predicate<? super Entity> filter,
			Operation<List<Entity>> original) {
		if (SectionCounts.plainWorld(world) && SectionCounts.count(world, box, SectionCounts.INVENTORY, 1, false) == 0) {
			if (Checks.SECTIONS.on) {
				List<Entity> game = original.call(world, except, box, filter);
				Checks.SECTIONS.count(game.isEmpty(), "hopper cart search at " + box + " found " + game);
				return game;
			}
			return new ArrayList<>();
		}
		return original.call(world, except, box, filter);
	}
}
