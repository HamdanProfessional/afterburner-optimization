package com.afterburner.event;

import net.neoforged.bus.ListenerList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.living.SpawnClusterSizeEvent;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.lang.reflect.Method;

public final class Listened {
	private static final Method LIST = listMethod();

	public static final ListenerList ENTITY_TICK_POST = lists(EntityTickEvent.Post.class);
	public static final ListenerList DESPAWN = lists(MobDespawnEvent.class);
	public static final ListenerList POTENTIAL_SPAWNS = lists(LevelEvent.PotentialSpawns.class);
	public static final ListenerList SPAWN_PLACEMENT = lists(MobSpawnEvent.SpawnPlacementCheck.class);
	public static final ListenerList SPAWN_POSITION = lists(MobSpawnEvent.PositionCheck.class);
	public static final ListenerList CLUSTER_SIZE = lists(SpawnClusterSizeEvent.class);
	public static final ListenerList MOB_GRIEFING = lists(EntityMobGriefingEvent.class);
	public static final ListenerList GAME_EVENT = lists(VanillaGameEvent.class);
	public static final ListenerList ENTER_SECTION = lists(EntityEvent.EnteringSection.class);
	public static final ListenerList FLUID_SOURCE = lists(CreateFluidSourceEvent.class);
	public static final ListenerList HEAL = lists(LivingHealEvent.class);
	public static final ListenerList BURN_TIME = lists(FurnaceFuelBurnTimeEvent.class);

	private Listened() {
	}

	private static Method listMethod() {
		try {
			Method method = NeoForge.EVENT_BUS.getClass().getDeclaredMethod("getListenerList", Class.class);
			method.setAccessible(true);
			return method;
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	private static ListenerList lists(Class<?> event) {
		if (LIST == null) return null;
		try {
			return (ListenerList) LIST.invoke(NeoForge.EVENT_BUS, event);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	public static boolean has(ListenerList list) {
		if (list == null) return true;
		try {
			return list.getListeners().length > 0;
		} catch (RuntimeException e) {
			return true;
		}
	}
}
