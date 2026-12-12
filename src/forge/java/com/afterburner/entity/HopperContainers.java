package com.afterburner.entity;

import com.afterburner.mixin.collision.LevelEntitiesAccessor;
import com.afterburner.mixin.collision.LevelEntityGetterAdapterAccessor;
import com.afterburner.mixin.entity.CompoundContainerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.util.AbortableIterationConsumer.Continuation;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public final class HopperContainers {
	public interface ItemCount {
		int afterburner$items();
	}

	public interface Remembered {
		@Nullable Found afterburner$found(boolean above);

		void afterburner$remember(boolean above, @Nullable Found found);
	}

	public record Found(BlockPos pos, BlockState state, Container container, BlockEntity own,
			@Nullable BlockEntity other, @Nullable BlockPos otherPos, @Nullable BlockState otherState) {
	}

	private HopperContainers() {
	}

	@SuppressWarnings("unchecked")
	public static boolean itemsAtMost(Level level, AABB box, int most) {
		LevelEntityGetter<Entity> entities = ((LevelEntitiesAccessor) level).afterburner$entities();
		if (!(entities instanceof LevelEntityGetterAdapter<Entity> adapter)) return false;
		int[] seen = new int[1];
		((LevelEntityGetterAdapterAccessor<Entity>) adapter).afterburner$sections().forEachAccessibleNonEmptySection(box, section -> {
			seen[0] += ((ItemCount) section).afterburner$items();
			return seen[0] > most ? Continuation.ABORT : Continuation.CONTINUE;
		});
		return seen[0] <= most;
	}

	public static boolean mayHaveItems(Level level, AABB box) {
		LevelEntityGetter<Entity> entities = ((LevelEntitiesAccessor) level).afterburner$entities();
		if (!(entities instanceof LevelEntityGetterAdapter<Entity> adapter)) return true;
		boolean[] any = new boolean[1];
		((LevelEntityGetterAdapterAccessor<Entity>) adapter).afterburner$sections().forEachAccessibleNonEmptySection(box, section -> {
			if (((ItemCount) section).afterburner$items() > 0) {
				any[0] = true;
				return Continuation.ABORT;
			}
			return Continuation.CONTINUE;
		});
		return any[0];
	}

	public static boolean isItem(Object entity) {
		return entity instanceof ItemEntity;
	}

	public static @Nullable Container recall(Level level, Remembered hopper, boolean above, BlockPos pos, @Nullable BlockState state) {
		Found found = hopper.afterburner$found(above);
		if (found == null || !found.pos.equals(pos)) return null;
		if (found.own.isRemoved() || (state != null ? state : level.getBlockState(pos)) != found.state) return null;
		if (found.other != null && (found.other.isRemoved() || level.getBlockState(found.otherPos) != found.otherState)) return null;
		return found.container;
	}

	public static void remember(Level level, Remembered hopper, boolean above, BlockPos pos, @Nullable Container found) {
		hopper.afterburner$remember(above, null);
		if (found == null) return;
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof WorldlyContainerHolder) return;
		BlockEntity own = level.getBlockEntity(pos);
		if (own == null) return;
		if (found == own) {
			hopper.afterburner$remember(above, new Found(pos.immutable(), state, found, own, null, null, null));
		} else if (found instanceof CompoundContainer compound) {
			Container first = ((CompoundContainerAccessor) compound).afterburner$first();
			Container second = ((CompoundContainerAccessor) compound).afterburner$second();
			Container other = first == own ? second : second == own ? first : null;
			if (other instanceof BlockEntity otherEntity) {
				BlockPos otherPos = otherEntity.getBlockPos();
				hopper.afterburner$remember(above, new Found(pos.immutable(), state, found, own, otherEntity, otherPos, level.getBlockState(otherPos)));
			}
		}
	}
}
