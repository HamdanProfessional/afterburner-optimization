package com.afterburner.world;

import java.util.ArrayList;
import java.lang.reflect.Field;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.GetCollisionBoxesEvent;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.common.eventhandler.ListenerList;

public final class CollisionEvents {
	private static final ListenerList LISTENERS = new GetCollisionBoxesEvent(null, null, null, new ArrayList<>()).getListenerList();
	private static final int BUS = busId(MinecraftForge.EVENT_BUS);

	private CollisionEvents() {
	}

	public static boolean unheard() {
		return BUS >= 0 && LISTENERS.getListeners(BUS).length == 0;
	}

	private static int busId(EventBus bus) {
		try {
			Field id = EventBus.class.getDeclaredField("busID");
			id.setAccessible(true);
			return id.getInt(bus);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return -1;
		}
	}
}
