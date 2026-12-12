package com.afterburner.entity;

import com.afterburner.Afterburner;
import com.afterburner.mixin.collision.LevelEntitiesAccessor;
import com.afterburner.mixin.collision.LevelEntityGetterAdapterAccessor;
import net.minecraft.util.AbortableIterationConsumer.Continuation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

public final class HopperSearch {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkHoppers");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	private HopperSearch() {
	}

	public interface Count {
		int afterburner$containers();
	}

	@SuppressWarnings("unchecked")
	public static @Nullable List<Entity> containers(Level level, AABB box, Predicate<? super Entity> selector) {
		LevelEntityGetter<Entity> entities = ((LevelEntitiesAccessor) level).afterburner$entities();
		if (selector != EntitySelector.CONTAINER_ENTITY_SELECTOR || !(entities instanceof LevelEntityGetterAdapter<Entity> adapter)) return null;
		List<Entity> found = new ArrayList<>();
		((LevelEntityGetterAdapterAccessor<Entity>) adapter).afterburner$sections().forEachAccessibleNonEmptySection(box, section ->
				((Count) section).afterburner$containers() == 0 ? Continuation.CONTINUE : section.getEntities(box, entity -> {
					if (selector.test(entity)) found.add(entity);
					return Continuation.CONTINUE;
				}));
		return found;
	}

	public static void check(List<Entity> found, List<Entity> vanilla) {
		CHECKED.incrementAndGet();
		if (!found.equals(vanilla) && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Hopper check failed: found {}, vanilla {}", found, vanilla);
		}
	}

	public static boolean holdsItems(Object entity) {
		return entity instanceof Container;
	}

	public static String summary() {
		return "hopper check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different";
	}
}
