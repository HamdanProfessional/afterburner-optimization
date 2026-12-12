package com.afterburner.event;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingPackSizeEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.eventbus.api.EventListenerHelper;

import java.lang.reflect.Field;

public final class Listened {
	private static final int BUS = busNumber();

	public static final ListenerList LIVING_TICK = lists(LivingEvent.LivingTickEvent.class);
	public static final ListenerList DESPAWN = lists(MobSpawnEvent.AllowDespawn.class);
	public static final ListenerList POTENTIAL_SPAWNS = lists(LevelEvent.PotentialSpawns.class);
	public static final ListenerList SPAWN_PLACEMENT = lists(MobSpawnEvent.SpawnPlacementCheck.class);
	public static final ListenerList SPAWN_POSITION = lists(MobSpawnEvent.PositionCheck.class);
	public static final ListenerList PACK_SIZE = lists(LivingPackSizeEvent.class);
	public static final ListenerList MOB_GRIEFING = lists(EntityMobGriefingEvent.class);
	public static final ListenerList GAME_EVENT = lists(VanillaGameEvent.class);
	public static final ListenerList ENTER_SECTION = lists(EntityEvent.EnteringSection.class);
	public static final ListenerList FLUID_SOURCE = lists(BlockEvent.CreateFluidSourceEvent.class);
	public static final ListenerList HEAL = lists(LivingHealEvent.class);
	public static final ListenerList BURN_TIME = lists(FurnaceFuelBurnTimeEvent.class);

	private Listened() {
	}

	private static ListenerList lists(Class<?> event) {
		return EventListenerHelper.getListenerList(event);
	}

	private static int busNumber() {
		try {
			Field field = MinecraftForge.EVENT_BUS.getClass().getDeclaredField("busID");
			field.setAccessible(true);
			return field.getInt(MinecraftForge.EVENT_BUS);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return -1;
		}
	}

	public static boolean has(ListenerList list) {
		if (BUS < 0) return true;
		try {
			return list.getListeners(BUS).length > 0;
		} catch (RuntimeException e) {
			return true;
		}
	}
}
