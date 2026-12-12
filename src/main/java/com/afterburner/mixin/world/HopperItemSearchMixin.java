package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.entity.SectionCounts;
import com.google.common.base.Predicate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityHopper.class)
public abstract class HopperItemSearchMixin {
	@WrapOperation(method = "getCaptureItems", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;getEntitiesWithinAABB(Ljava/lang/Class;Lnet/minecraft/util/math/AxisAlignedBB;Lcom/google/common/base/Predicate;)Ljava/util/List;"))
	private static List<EntityItem> ab$noItems(World world, Class<EntityItem> type, AxisAlignedBB box, Predicate<? super EntityItem> filter,
			Operation<List<EntityItem>> original) {
		if (SectionCounts.plainWorld(world) && SectionCounts.count(world, box, SectionCounts.ITEM, 1, true) == 0) {
			if (Checks.SECTIONS.on) {
				List<EntityItem> game = original.call(world, type, box, filter);
				Checks.SECTIONS.count(game.isEmpty(), "hopper item search at " + box + " found " + game);
				return game;
			}
			return new ArrayList<>();
		}
		return original.call(world, type, box, filter);
	}
}
