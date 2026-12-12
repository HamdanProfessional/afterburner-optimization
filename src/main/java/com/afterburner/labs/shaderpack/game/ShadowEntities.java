package com.afterburner.labs.shaderpack.game;

import com.afterburner.client.render.EntityCulling;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ShadowEntities {
	private static final int FIRST = 1 << 23;
	private static final int BASE = 1 << 24;
	private static final int BLOCK = 1 << 22;
	private static final double OUT_OF_VIEW = 48.0;

	private static final Set<Entity> FOR_CAMERA = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final List<EntityRenderState> STATES = new ArrayList<>();
	private static double range, hiddenRange;
	private static boolean drawing;
	private static boolean entitiesOn = true, blocksOn = true, playerOn = true;
	private static @Nullable SubmitNodeStorage storage;
	private static @Nullable SubmitNodeCollector collector;
	private static @Nullable SubmitNodeStorage blockStorage;
	private static @Nullable SubmitNodeCollector blockCollector;

	private ShadowEntities() {
	}

	public static void begin() {
		FOR_CAMERA.clear();
		STATES.clear();
		PackToggles.Values toggles = PackToggles.of(Shaderpacks.loaded());
		entitiesOn = toggles.shadowEntities();
		blocksOn = toggles.shadowBlockEntities();
		playerOn = toggles.shadowPlayer();
		range = Math.min(Shaderpacks.entityShadowRange(), OUT_OF_VIEW);
		hiddenRange = Shaderpacks.entityShadowRange();
	}

	public static void forCamera(Entity entity) {
		if (range > 0.0) FOR_CAMERA.add(entity);
	}

	public static void extract(Minecraft mc, @Nullable ClientLevel level, Camera camera, DeltaTracker delta) {
		if (range <= 0.0 || level == null) return;
		Vec3 at = camera.position();
		double reach = range * range, hiddenReach = hiddenRange * hiddenRange;
		TickRateManager ticks = level.tickRateManager();
		EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
		for (Entity entity : level.entitiesForRendering()) {
			if (!entitiesOn) {
				if (entity != camera.entity() || !playerOn) continue;
			} else if (FOR_CAMERA.contains(entity)) {
				continue;
			}
			if (entity.tickCount == 0 || entity.distanceToSqr(at) > (EntityCulling.hiddenThisFrame(entity) ? hiddenReach : reach)) continue;
			if (entity instanceof LocalPlayer && camera.entity() != entity) continue;
			if (entity != camera.entity() && !entity.shouldRender(at.x, at.y, at.z)) continue;
			STATES.add(dispatcher.extractEntity(entity, delta.getGameTimeDeltaPartialTick(!ticks.isEntityFrozen(entity))));
		}
		FOR_CAMERA.clear();
	}

	public static void submit(EntityRenderDispatcher dispatcher, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector output) {
		if (STATES.isEmpty() || !(output instanceof SubmitNodeStorage nodes)) {
			STATES.clear();
			return;
		}
		SubmitNodeCollector shadowOnly = collector(nodes);
		Vec3 at = camera.pos;
		for (EntityRenderState state : STATES) {
			dispatcher.submit(state, camera, state.x - at.x(), state.y - at.y(), state.z - at.z(), poseStack, shadowOnly);
		}
		STATES.clear();
	}

	public static SubmitNodeCollector blockEntities(SubmitNodeCollector output) {
		if (entitiesOn == blocksOn || !(output instanceof SubmitNodeStorage nodes)) return output;
		SubmitNodeCollector c = blockCollector;
		if (c != null && blockStorage == nodes) return c;
		c = collector(nodes, BLOCK, "ShadowEntities block entity collector");
		blockStorage = nodes;
		blockCollector = c;
		return c;
	}

	private static SubmitNodeCollector collector(SubmitNodeStorage nodes) {
		SubmitNodeCollector c = collector;
		if (c != null && storage == nodes) return c;
		c = collector(nodes, BASE, "ShadowEntities collector");
		storage = nodes;
		collector = c;
		return c;
	}

	private static SubmitNodeCollector collector(SubmitNodeStorage nodes, int base, String name) {
		return (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class},
			(proxy, method, args) -> {
				if (method.getDeclaringClass() == Object.class) {
					return switch (method.getName()) {
						case "hashCode" -> System.identityHashCode(proxy);
						case "equals" -> proxy == args[0];
						default -> name;
					};
				}
				if (method.getName().equals("order") && args != null && args.length == 1 && args[0] instanceof Integer order) {
					return nodes.order(base + order);
				}
				try {
					return method.invoke(nodes.order(base), args);
				} catch (InvocationTargetException e) {
					throw e.getCause();
				}
			});
	}

	public static ObjectCollection<SubmitNodeCollection> orders(Int2ObjectAVLTreeMap<SubmitNodeCollection> orders, ObjectCollection<SubmitNodeCollection> all) {
		if (orders.isEmpty()) return all;
		if (!drawing) return orders.lastIntKey() < FIRST ? all : orders.headMap(FIRST).values();
		if (entitiesOn && blocksOn) return all;
		ObjectArrayList<SubmitNodeCollection> picked = new ObjectArrayList<>();
		for (Int2ObjectMap.Entry<SubmitNodeCollection> e : orders.int2ObjectEntrySet()) {
			int order = e.getIntKey();
			boolean draw = order >= FIRST ? entitiesOn || playerOn : order >= BLOCK ? blocksOn : entitiesOn;
			if (draw) picked.add(e.getValue());
		}
		return picked;
	}

	static void drawing(boolean on) {
		drawing = on;
	}
}
