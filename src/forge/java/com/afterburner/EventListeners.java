package com.afterburner;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventListenerHelper;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.IEventListener;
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

import java.util.function.Consumer;

public final class EventListeners {
	private static final int BUS = findBus();

	public static final Watch LIVING_TICK = new Watch(LivingEvent.LivingTickEvent.class);
	public static final Watch DESPAWN = new Watch(MobSpawnEvent.AllowDespawn.class);
	public static final Watch POTENTIAL_SPAWNS = new Watch(LevelEvent.PotentialSpawns.class);
	public static final Watch SPAWN_PLACEMENT = new Watch(MobSpawnEvent.SpawnPlacementCheck.class);
	public static final Watch SPAWN_POSITION = new Watch(MobSpawnEvent.PositionCheck.class);
	public static final Watch PACK_SIZE = new Watch(LivingPackSizeEvent.class);
	public static final Watch MOB_GRIEFING = new Watch(EntityMobGriefingEvent.class);
	public static final Watch GAME_EVENT = new Watch(VanillaGameEvent.class);
	public static final Watch NEIGHBOR_NOTIFY = new Watch(BlockEvent.NeighborNotifyEvent.class);
	public static final Watch ENTER_SECTION = new Watch(EntityEvent.EnteringSection.class);
	public static final Watch FLUID_SOURCE = new Watch(BlockEvent.CreateFluidSourceEvent.class);
	public static final Watch HEAL = new Watch(LivingHealEvent.class);
	public static final Watch BURN_TIME = new Watch(FurnaceFuelBurnTimeEvent.class);

	private EventListeners() {
	}

	public static final class Probe extends Event {
		public Probe() {
		}
	}

	private static int findBus() {
		Consumer<Probe> listener = event -> {
		};
		IEventBus bus = MinecraftForge.EVENT_BUS;
		try {
			bus.addListener(listener);
			try {
				ListenerList list = EventListenerHelper.getListenerList(Probe.class);
				for (int id = 0; id < 64; id++) {
					IEventListener[] listeners;
					try {
						listeners = list.getListeners(id);
					} catch (RuntimeException e) {
						break;
					}
					for (IEventListener found : listeners) {
						if (!(found instanceof EventPriority)) return id;
					}
				}
			} finally {
				bus.unregister(listener);
			}
		} catch (RuntimeException | LinkageError e) {
			Afterburner.LOGGER.warn("Quiet events: could not read Forge's lists of listeners, no events are skipped", e);
			return -1;
		}
		Afterburner.LOGGER.warn("Quiet events: could not tell which bus is Forge's, no events are skipped");
		return -1;
	}

	public static final class Watch {
		private final Class<? extends Event> type;
		private volatile ListenerList list;

		private Watch(Class<? extends Event> type) {
			this.type = type;
		}

		public boolean listened() {
			if (BUS < 0) return true;
			try {
				ListenerList lists = this.list;
				if (lists == null) this.list = lists = EventListenerHelper.getListenerList(this.type);
				for (IEventListener listener : lists.getListeners(BUS)) {
					if (!(listener instanceof EventPriority)) return true;
				}
				return false;
			} catch (RuntimeException e) {
				return true;
			}
		}
	}
}
