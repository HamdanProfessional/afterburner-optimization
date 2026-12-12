package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.BoxShape;
import com.afterburner.collision.CollisionChunks;
import com.afterburner.collision.CollisionCheck;
import com.afterburner.collision.CollisionChunks;
import com.afterburner.collision.CollisionKinds;
import com.google.common.collect.AbstractIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

@Mixin(BlockCollisions.class)
public abstract class BlockCollisionsMixin<T> extends AbstractIterator<T> {
	@Unique
	private static final ThreadLocal<Boolean> MAKING_VANILLA_TWIN = ThreadLocal.withInitial(() -> false);

	@Shadow
	@Final
	private AABB box;
	@Shadow
	@Final
	private CollisionContext context;
	@Shadow
	@Final
	private BlockPos.MutableBlockPos pos;
	@Shadow
	@Final
	private VoxelShape entityShape;
	@Shadow
	@Final
	private CollisionGetter collisionGetter;
	@Shadow
	@Final
	private boolean onlySuffocatingBlocks;
	@Shadow
	@Final
	private BiFunction<BlockPos.MutableBlockPos, VoxelShape, T> resultProvider;

	@Unique
	private int afterburner$minX, afterburner$minY, afterburner$minZ, afterburner$maxX, afterburner$maxY, afterburner$maxZ;
	@Unique
	private int afterburner$x, afterburner$y, afterburner$z;
	@Unique
	private @Nullable LevelChunk afterburner$chunk;
	@Unique
	private LevelChunkSection @Nullable [] afterburner$sections;
	@Unique
	private int afterburner$minSectionY;
	@Unique
	private @Nullable BlockGetter afterburner$lastChunk;
	@Unique
	private int afterburner$lastChunkX, afterburner$lastChunkZ;
	@Unique
	private boolean afterburner$vanilla;
	@Unique
	private @Nullable BlockCollisions<Object[]> afterburner$twin;

	@Shadow
	protected abstract @Nullable BlockGetter getChunk(int x, int z);

	@Inject(method = "<init>(Lnet/minecraft/world/level/CollisionGetter;Lnet/minecraft/world/phys/shapes/CollisionContext;Lnet/minecraft/world/phys/AABB;ZLjava/util/function/BiFunction;)V",
			at = @At("TAIL"))
	private void afterburner$init(CollisionGetter getter, CollisionContext context, AABB box, boolean onlySuffocating,
			BiFunction<BlockPos.MutableBlockPos, VoxelShape, T> provider, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		afterburner$minX = afterburner$x = Mth.floor(box.minX - 1.0E-7) - 1;
		afterburner$maxX = Mth.floor(box.maxX + 1.0E-7) + 1;
		afterburner$minY = afterburner$y = Mth.floor(box.minY - 1.0E-7) - 1;
		afterburner$maxY = Mth.floor(box.maxY + 1.0E-7) + 1;
		afterburner$minZ = afterburner$z = Mth.floor(box.minZ - 1.0E-7) - 1;
		afterburner$maxZ = Mth.floor(box.maxZ + 1.0E-7) + 1;
		if (!CollisionCheck.ENABLED) return;
		if (MAKING_VANILLA_TWIN.get()) {
			afterburner$vanilla = true;
		} else {
			MAKING_VANILLA_TWIN.set(true);
			try {
				afterburner$twin = new BlockCollisions<>(getter, context, box, onlySuffocating, (p, shape) -> new Object[]{p.immutable(), shape});
			} finally {
				MAKING_VANILLA_TWIN.set(false);
			}
		}
	}

	@Inject(method = "computeNext", at = @At("HEAD"), cancellable = true)
	private void afterburner$computeNext(CallbackInfoReturnable<T> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		if (afterburner$vanilla) return;
		VoxelShape shape = afterburner$find();
		if (afterburner$twin != null) afterburner$check(shape);
		cir.setReturnValue(shape != null ? resultProvider.apply(pos, shape) : endOfData());
	}

	@Unique
	private @Nullable VoxelShape afterburner$find() {
		int minX = afterburner$minX, maxX = afterburner$maxX, minY = afterburner$minY, maxY = afterburner$maxY, maxZ = afterburner$maxZ;
		for (; afterburner$z <= maxZ; afterburner$z++, afterburner$y = minY) {
			int z = afterburner$z;
			int zEdge = z == afterburner$minZ || z == maxZ ? 1 : 0;
			for (; afterburner$y <= maxY; afterburner$y++, afterburner$x = minX) {
				int y = afterburner$y;
				int yzEdges = zEdge + (y == minY || y == maxY ? 1 : 0);
				while (afterburner$x <= maxX) {
					int x = afterburner$x++;
					int type = yzEdges + (x == minX || x == maxX ? 1 : 0);
					if (type == 3) continue;
					BlockState state = afterburner$state(x, y, z, type);
					if (state == null || state.isAir()) continue;
					if (onlySuffocatingBlocks && !state.isSuffocating(getChunk(x, z), pos)) continue;
					if (type == 1 && !state.hasLargeCollisionShape()) continue;
					if (type == 2 && !state.is(Blocks.MOVING_PISTON)) continue;
					VoxelShape blockShape = context.getCollisionShape(state, collisionGetter, pos);
					if (blockShape == Shapes.block()) {
						if (box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0)) return blockShape.move(pos);
					} else if (!blockShape.isEmpty() && !afterburner$misses(blockShape, x, y, z)) {
						VoxelShape shape = blockShape.move(pos);
						if (afterburner$bumps(blockShape, shape, x, y, z)) return shape;
					}
				}
			}
		}
		return null;
	}

	@Unique
	private boolean afterburner$bumps(VoxelShape blockShape, VoxelShape shape, int x, int y, int z) {
		if (entityShape.getClass() == ArrayVoxelShape.class && ((BoxShape) blockShape).afterburner$isBox()
				&& afterburner$overlap(blockShape.min(Direction.Axis.X) + x, blockShape.max(Direction.Axis.X) + x, box.minX, box.maxX)
				&& afterburner$overlap(blockShape.min(Direction.Axis.Y) + y, blockShape.max(Direction.Axis.Y) + y, box.minY, box.maxY)
				&& afterburner$overlap(blockShape.min(Direction.Axis.Z) + z, blockShape.max(Direction.Axis.Z) + z, box.minZ, box.maxZ)) {
			return true;
		}
		return Shapes.joinIsNotEmpty(shape, entityShape, BooleanOp.AND);
	}

	@Unique
	private boolean afterburner$misses(VoxelShape blockShape, int x, int y, int z) {
		return entityShape.getClass() == ArrayVoxelShape.class && ((BoxShape) blockShape).afterburner$isBox()
				&& (afterburner$apart(blockShape.min(Direction.Axis.X) + x, blockShape.max(Direction.Axis.X) + x, box.minX, box.maxX)
				|| afterburner$apart(blockShape.min(Direction.Axis.Y) + y, blockShape.max(Direction.Axis.Y) + y, box.minY, box.maxY)
				|| afterburner$apart(blockShape.min(Direction.Axis.Z) + z, blockShape.max(Direction.Axis.Z) + z, box.minZ, box.maxZ));
	}

	@Unique
	private static boolean afterburner$apart(double min, double max, double boxMin, double boxMax) {
		return Math.max(min, boxMin) - Math.min(max, boxMax) > 5.0E-7;
	}

	@Unique
	private static boolean afterburner$overlap(double min, double max, double boxMin, double boxMax) {
		return Math.min(max, boxMax) - Math.max(min, boxMin) > 5.0E-7;
	}

	@Unique
	private @Nullable BlockGetter afterburner$chunkAt(int x, int z) {
		int chunkX = x >> 4, chunkZ = z >> 4;
		if (afterburner$lastChunk != null && afterburner$lastChunkX == chunkX && afterburner$lastChunkZ == chunkZ) return afterburner$lastChunk;
		BlockGetter chunk = afterburner$lookUpChunk(x, z);
		if (chunk != null) {
			afterburner$lastChunk = chunk;
			afterburner$lastChunkX = chunkX;
			afterburner$lastChunkZ = chunkZ;
		}
		return chunk;
	}

	@Unique
	private @Nullable BlockGetter afterburner$lookUpChunk(int x, int z) {
		if (!(collisionGetter instanceof ServerLevel level) || !level.getServer().isSameThread()) return getChunk(x, z);
		LevelChunk known = CollisionChunks.known(level, x >> 4, z >> 4);
		if (known != null) return known;
		BlockGetter answer = getChunk(x, z);
		CollisionChunks.remember(level, x >> 4, z >> 4, answer);
		return answer;
	}

	@Unique
	private @Nullable BlockState afterburner$state(int x, int y, int z, int type) {
		BlockGetter chunk = afterburner$chunkAt(x, z);
		if (chunk == null) return null;
		pos.set(x, y, z);
		if (chunk != afterburner$chunk) {
			afterburner$chunk = null;
			if (chunk.getClass() == LevelChunk.class && !((LevelChunk) chunk).getLevel().isDebug()) {
				afterburner$chunk = (LevelChunk) chunk;
				afterburner$sections = afterburner$chunk.getSections();
				afterburner$minSectionY = afterburner$chunk.getMinSectionY();
			} else {
				return chunk.getBlockState(pos);
			}
		}
		int index = (y >> 4) - afterburner$minSectionY;
		LevelChunkSection[] sections = afterburner$sections;
		if (index < 0 || index >= sections.length) return Blocks.AIR.defaultBlockState();
		LevelChunkSection section = sections[index];
		if (section.hasOnlyAir()) return Blocks.AIR.defaultBlockState();
		if (type != 0 && (((CollisionKinds.Section) section).afterburner$collisionKinds() & type) == 0) return Blocks.AIR.defaultBlockState();
		return section.getBlockState(x & 15, y & 15, z & 15);
	}

	@Unique
	private void afterburner$check(@Nullable VoxelShape shape) {
		BlockCollisions<Object[]> twin = Objects.requireNonNull(afterburner$twin);
		Object[] expected = twin.hasNext() ? twin.next() : null;
		boolean same = expected == null ? shape == null
				: shape != null && expected[0].equals(pos) && sameShape((VoxelShape) expected[1], shape);
		CollisionCheck.result("block", same, expected == null ? "vanilla found nothing, got " + pos
				: "vanilla found " + expected[0] + " " + ((VoxelShape) expected[1]).toAabbs() + ", got " + (shape == null ? "nothing" : pos + " " + shape.toAabbs()));
	}

	@Unique
	private static boolean sameShape(VoxelShape a, VoxelShape b) {
		List<AABB> boxesA = a.toAabbs(), boxesB = b.toAabbs();
		return boxesA.equals(boxesB);
	}
}
