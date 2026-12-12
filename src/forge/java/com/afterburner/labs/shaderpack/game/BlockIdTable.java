package com.afterburner.labs.shaderpack.game;

import com.afterburner.client.render.TerrainExtras;
import com.afterburner.labs.shaderpack.BlockIdRules;
import com.afterburner.labs.shaderpack.PackIdMaps;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Map;
import java.util.Set;

final class BlockIdTable {
	private BlockIdTable() {
	}

	static int[] of(BlockIdRules rules) {
		int[] table = new int[Block.BLOCK_STATE_REGISTRY.size()];
		for (BlockIdRules.Rule rule : rules.rules) {
			if (rule.tag()) continue;
			Identifier id = Identifier.tryBuild(rule.namespace(), rule.path());
			if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) continue;
			Block block = BuiltInRegistries.BLOCK.getValue(id);
			if (block == null) continue;
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				if (!matches(block, state, rule.properties())) continue;
				int at = Block.BLOCK_STATE_REGISTRY.getId(state);
				if (at >= 0 && at < table.length) table[at] = rule.id() + 1;
			}
		}
		for (BlockIdRules.Rule rule : rules.rules) {
			if (!rule.tag()) continue;
			Identifier id = Identifier.tryBuild(rule.namespace(), rule.path());
			if (id == null) continue;
			for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, id))) {
				Block block = holder.value();
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					if (!matches(block, state, rule.properties())) continue;
					int at = Block.BLOCK_STATE_REGISTRY.getId(state);
					if (at >= 0 && at < table.length && table[at] == 0) table[at] = rule.id() + 1;
				}
			}
		}
		return table;
	}

	static @org.jspecify.annotations.Nullable TagKey<Block> tagOf(String namespace, String path) {
		String name = PackIdMaps.tagName(namespace, path);
		Identifier id = name == null ? null : Identifier.tryParse(name);
		return id == null ? null : TagKey.create(Registries.BLOCK, id);
	}

	private static boolean matches(Block block, BlockState state, Map<String, Set<String>> properties) {
		for (Map.Entry<String, Set<String>> p : properties.entrySet()) {
			Property<?> property = block.getStateDefinition().getProperty(p.getKey());
			if (property == null || !p.getValue().contains(valueName(state, property))) return false;
		}
		return true;
	}

	private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
		return property.getName(state.getValue(property));
	}
}
