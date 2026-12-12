package com.afterburner.ai;

import com.afterburner.Afterburner;
import net.minecraft.world.level.block.Block;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

final class FabricPathTypes {
	private static final boolean KNOWN;
	private static final MethodHandle PROVIDER;

	static {
		boolean known = true;
		MethodHandle provider = null;
		try {
			Class<?> registry = Class.forName("net.fabricmc.fabric.api.registry.LandPathNodeTypesRegistry", false, FabricPathTypes.class.getClassLoader());
			provider = MethodHandles.publicLookup().findStatic(registry, "getPathNodeTypeProvider",
					MethodType.methodType(registry.getMethod("getPathNodeTypeProvider", Block.class).getReturnType(), Block.class));
		} catch (ClassNotFoundException e) {
		} catch (ReflectiveOperationException | RuntimeException e) {
			known = false;
			Afterburner.LOGGER.warn("Afterburner can't read Fabric API's path types, so the faster pathfinding shortcut stays out of the way: {}", e.toString());
		}
		KNOWN = known;
		PROVIDER = provider;
	}

	private FabricPathTypes() {
	}

	static boolean hasOwn(Object block) {
		if (!KNOWN) return true;
		if (PROVIDER == null) return false;
		try {
			return PROVIDER.invoke((Block) block) != null;
		} catch (Throwable t) {
			return true;
		}
	}
}
