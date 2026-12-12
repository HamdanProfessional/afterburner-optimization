package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.world.StructureIndex;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MapGenStructure.class)
public abstract class StructureIndexMixin {
	@Shadow
	protected Long2ObjectMap<StructureStart> structureMap;

	@Unique
	private StructureIndex ab$index;

	@Inject(method = "getStructureAt", at = @At("HEAD"), cancellable = true)
	private void ab$structureAt(BlockPos pos, CallbackInfoReturnable<StructureStart> cir) {
		StructureIndex index = ab$index();
		if (index == null) return;
		StructureStart found = null;
		for (StructureStart start : index.near(pos)) {
			if (ab$holds(start, pos)) {
				found = start;
				break;
			}
		}
		if (Checks.STRUCTURES.on) {
			StructureStart game = null;
			for (StructureStart start : structureMap.values()) {
				if (ab$holds(start, pos)) {
					game = start;
					break;
				}
			}
			Checks.STRUCTURES.count(game == found, "structure at " + pos + ": " + found + ", the game finds " + game);
			found = game;
		}
		cir.setReturnValue(found);
	}

	@Inject(method = "isPositionInStructure", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/gen/structure/MapGenStructure;initializeStructureData(Lnet/minecraft/world/World;)V", shift = At.Shift.AFTER),
			cancellable = true)
	private void ab$inStructure(World world, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		StructureIndex index = ab$index();
		if (index == null) return;
		boolean found = false;
		for (StructureStart start : index.near(pos)) {
			if (start.isSizeableStructure() && start.getBoundingBox().isVecInside(pos)) {
				found = true;
				break;
			}
		}
		if (Checks.STRUCTURES.on) {
			boolean game = false;
			for (StructureStart start : structureMap.values()) {
				if (start.isSizeableStructure() && start.getBoundingBox().isVecInside(pos)) {
					game = true;
					break;
				}
			}
			Checks.STRUCTURES.count(game == found, "in structure at " + pos + ": " + found + ", the game says " + game);
			found = game;
		}
		cir.setReturnValue(found);
	}

	@Unique
	private StructureIndex ab$index() {
		Long2ObjectMap<StructureStart> map = structureMap;
		StructureIndex index = ab$index;
		if (index == null || !index.current(map)) {
			if (map == null) return null;
			ab$index = index = StructureIndex.build(map);
		}
		return index.usable() ? index : null;
	}

	@Unique
	private static boolean ab$holds(StructureStart start, BlockPos pos) {
		if (!start.isSizeableStructure() || !start.getBoundingBox().isVecInside(pos)) return false;
		for (StructureComponent piece : start.getComponents()) {
			if (piece.getBoundingBox().isVecInside(pos)) return true;
		}
		return false;
	}
}
