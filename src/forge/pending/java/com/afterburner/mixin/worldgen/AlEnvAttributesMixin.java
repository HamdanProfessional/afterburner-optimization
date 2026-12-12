package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.AllocCheck;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.stream.Stream;

@Mixin(EnvironmentAttributeSystem.class)
public abstract class AlEnvAttributesMixin {
	@Unique
	private record Memo(WeakReference<HolderLookup<Biome>> biomes, List<EnvironmentAttribute<?>> attributes) {
	}

	@Unique
	private static volatile Memo afterburner$memo;

	@Shadow
	private static <Value> void addBiomeLayerForAttribute(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<Value> attribute, BiomeManager biomeManager) {
		throw new AssertionError();
	}

	@Overwrite
	private static void addBiomeLayer(EnvironmentAttributeSystem.Builder builder, HolderLookup<Biome> biomes, BiomeManager biomeManager) {
		Memo memo = afterburner$memo;
		List<EnvironmentAttribute<?>> attributes;
		if (memo != null && memo.biomes().get() == biomes) {
			attributes = memo.attributes();
			if (AllocCheck.CHECK) {
				AllocCheck.note(AllocCheck.ENV, attributes.equals(afterburner$find(biomes)), "attributes of the biomes");
			}
		} else {
			attributes = afterburner$find(biomes);
			afterburner$memo = new Memo(new WeakReference<>(biomes), attributes);
		}
		for (int i = 0, n = attributes.size(); i < n; i++) {
			afterburner$layer(builder, attributes.get(i), biomeManager);
		}
	}

	@Unique
	private static List<EnvironmentAttribute<?>> afterburner$find(HolderLookup<Biome> biomes) {
		Stream<EnvironmentAttribute<?>> provided = biomes.listElements()
				.flatMap(biome -> biome.value().getAttributes().keySet().stream())
				.distinct();
		return provided.toList();
	}

	@Unique
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void afterburner$layer(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<?> attribute, BiomeManager biomeManager) {
		addBiomeLayerForAttribute(builder, (EnvironmentAttribute) attribute, biomeManager);
	}
}
