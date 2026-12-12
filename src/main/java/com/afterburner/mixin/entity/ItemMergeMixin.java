package com.afterburner.mixin.entity;

import com.afterburner.Checks;
import com.afterburner.entity.SectionCounts;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityItem.class)
public abstract class ItemMergeMixin {
	@WrapOperation(method = "searchForOtherItemsNearby", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;getEntitiesWithinAABB(Ljava/lang/Class;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;"))
	private List<EntityItem> ab$alone(World world, Class<EntityItem> type, AxisAlignedBB box, Operation<List<EntityItem>> original) {
		Entity self = (Entity) (Object) this;
		if (SectionCounts.plainWorld(world) && ab$searched(self, box) && SectionCounts.count(world, box, SectionCounts.ITEM, 2, true) <= 1) {
			if (Checks.SECTIONS.on) {
				List<EntityItem> game = original.call(world, type, box);
				Checks.SECTIONS.count(game.isEmpty() || game.size() == 1 && game.get(0) == self, "item merge search found " + game);
				return game;
			}
			return new ArrayList<>();
		}
		return original.call(world, type, box);
	}

	@org.spongepowered.asm.mixin.Unique
	private static boolean ab$searched(Entity self, AxisAlignedBB box) {
		if (!self.addedToChunk || self.world.getChunkProvider().getLoadedChunk(self.chunkCoordX, self.chunkCoordZ) == null) return false;
		double reach = World.MAX_ENTITY_RADIUS;
		int cx = self.chunkCoordX, cz = self.chunkCoordZ, cy = self.chunkCoordY;
		return cx >= MathHelper.floor((box.minX - reach) / 16.0D) && cx < MathHelper.ceil((box.maxX + reach) / 16.0D)
				&& cz >= MathHelper.floor((box.minZ - reach) / 16.0D) && cz < MathHelper.ceil((box.maxZ + reach) / 16.0D)
				&& cy >= MathHelper.clamp(MathHelper.floor((box.minY - reach) / 16.0D), 0, 15)
				&& cy <= MathHelper.clamp(MathHelper.floor((box.maxY + reach) / 16.0D), 0, 15);
	}
}
