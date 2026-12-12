package com.afterburner.ai;

import com.afterburner.Afterburner;
import net.minecraft.world.level.block.Block;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

final class FabricPathTypes {
	private static final String[] REGISTRIES = {
			"net.fabricmc.fabric.api.registry.LandPathTypeRegistry",
			"net.fabricmc.fabric.api.registry.LandPathNodeTypesRegistry"};
	private static final MethodHandle PROVIDER;

	static {
		MethodHandle provider = null;
		boolean found = false;
		for (String name : REGISTRIES) {
			Class<?> registry;
			try {
				registry = Class.forName(name, false, FabricPathTypes.class.getClassLoader());
			} catch (ClassNotFoundException e) {
				continue;
			}
			found = true;
			try {
				for (Method method : registry.getMethods()) {
					if (Modifier.isStatic(method.getModifiers()) && method.getParameterCount() == 1 && method.getParameterTypes()[0] == Block.class
							&& method.getName().startsWith("getPath") && provider == null) {
						provider = MethodHandles.publicLookup().unreflect(method);
					}
				}
			} catch (ReflectiveOperationException | RuntimeException e) {
				provider = null;
			}
			break;
		}
		if (found && provider == null) {
			Afterburner.LOGGER.warn("Afterburner can't read Fabric API's path types; blocks with their own are all counted as changing a step");
		}
		PROVIDER = provider;
		UNKNOWN = found && provider == null;
	}

	private static final boolean UNKNOWN;

	private FabricPathTypes() {
	}

	static boolean hasOwn(Object block) {
		if (UNKNOWN) return true;
		if (PROVIDER == null) return false;
		try {
			return PROVIDER.invoke(block) != null;
		} catch (Throwable t) {
			return true;
		}
	}
}
