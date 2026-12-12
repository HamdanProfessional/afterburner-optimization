package com.afterburner;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventListenerHelper;
import net.minecraftforge.eventbus.api.EventPriority;

public final class ForgeEvents {
	private static final class Probe extends Event {
	}

	private static final ClassValue<ListenerList> LISTS = new ClassValue<>() {
		@Override
		protected ListenerList computeValue(Class<?> type) {
			return EventListenerHelper.getListenerList(type);
		}
	};

	private static volatile int bus = -2;
	private static volatile boolean broken;

	private ForgeEvents() {
	}

	public static boolean heard(Class<? extends Event> type) {
		if (broken) return true;
		try {
			int id = bus;
			if (id == -2) id = findBus();
			if (id < 0) return true;
			return LISTS.get(type).getListeners(id).length != 0;
		} catch (RuntimeException | LinkageError e) {
			broken = true;
			Afterburner.LOGGER.warn("Could not look up the listeners of {}, so its events are made as usual", type.getName(), e);
			return true;
		}
	}

	private static synchronized int findBus() {
		if (bus != -2) return bus;
		int found = -1;
		MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, Probe.class, event -> {
		});
		ListenerList list = EventListenerHelper.getListenerList(Probe.class);
		for (int id = 0; id < 256 && found < 0; id++) {
			try {
				if (list.getListeners(id).length != 0) found = id;
			} catch (RuntimeException e) {
				break;
			}
		}
		if (found < 0) Afterburner.LOGGER.warn("Could not find Forge's event bus, so events are made as usual");
		bus = found;
		return found;
	}
}
