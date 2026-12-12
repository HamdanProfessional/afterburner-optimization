package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.entity.SectionCounts;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(World.class)
public abstract class CollisionBlocksMixin {
	@Unique
	private Chunk ab$collisionChunk;

	@ModifyVariable(method = "getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;ZLjava/util/List;)Z",
			at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private AxisAlignedBB ab$freshCheck(AxisAlignedBB box) {
		ab$collisionChunk = null;
		return box;
	}

	@Redirect(method = "getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;ZLjava/util/List;)Z",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/state/IBlockState;"),
			require = 0)
	private IBlockState ab$keptChunk(World world, BlockPos pos) {
		int y = pos.getY();
		if (y < 0 || y >= 256 || !SectionCounts.plainWorld(world)) return world.getBlockState(pos);
		int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
		Chunk chunk = ab$collisionChunk;
		if (chunk == null || chunk.x != cx || chunk.z != cz) {
			chunk = world.getChunk(cx, cz);
			ab$collisionChunk = chunk;
		}
		IBlockState state = chunk.getBlockState(pos);
		if (Checks.COLLISION_BLOCKS.on) {
			IBlockState game = world.getBlockState(pos);
			Checks.COLLISION_BLOCKS.count(game == state, "block at " + pos + ": " + state + ", the game reads " + game);
			return game;
		}
		return state;
	}
}
