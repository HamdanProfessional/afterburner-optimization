package com.afterburner.worldgen;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class TemplateCache {
	private static final long IDLE_NANOS = Math.max(1, Long.getLong("afterburner.templateIdleSeconds", 300)) * 1_000_000_000L;

	public interface Forgetting {
		Map<ResourceLocation, Optional<StructureTemplate>> afterburner$templates();

		Map<ResourceLocation, Long> afterburner$lastUsed();
	}

	public interface Edited {
		boolean afterburner$edited();

		void afterburner$markEdited();
	}

	private TemplateCache() {
	}

	public static Map<ResourceLocation, Long> newUseMap() {
		return new ConcurrentHashMap<>();
	}

	public static void forgetIdle(Forgetting manager) {
		long now = System.nanoTime();
		Map<ResourceLocation, Optional<StructureTemplate>> templates = manager.afterburner$templates();
		manager.afterburner$lastUsed().entrySet().removeIf(use -> {
			if (now - use.getValue() < IDLE_NANOS) return false;
			Optional<StructureTemplate> template = templates.get(use.getKey());
			if (template != null && template.isPresent() && ((Edited) template.get()).afterburner$edited()) return false;
			templates.remove(use.getKey());
			return true;
		});
	}
}
