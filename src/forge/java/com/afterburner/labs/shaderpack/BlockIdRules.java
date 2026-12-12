package com.afterburner.labs.shaderpack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BlockIdRules {
	public record Rule(int id, String namespace, String path, Map<String, Set<String>> properties, boolean tag) {
		public Rule(int id, String namespace, String path, Map<String, Set<String>> properties) {
			this(id, namespace, path, properties, false);
		}
	}

	public static final int MAX_ID = 65534;

	public final List<Rule> rules;
	public final List<String> warnings;

	private BlockIdRules(List<Rule> rules, List<String> warnings) {
		this.rules = rules;
		this.warnings = warnings;
	}

	public static final BlockIdRules NONE = new BlockIdRules(List.of(), List.of());

	public static BlockIdRules parse(PackProperties properties) {
		List<Rule> rules = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		for (PackProperties.Entry e : properties.withPrefix("block.")) {
			int id;
			try {
				id = Integer.parseInt(e.key().substring("block.".length()).strip());
			} catch (NumberFormatException ex) {
				warnings.add("block.properties: " + e.key() + " isn't a number");
				continue;
			}
			if (id < 0 || id > MAX_ID) {
				warnings.add("block.properties: " + e.key() + " is past " + MAX_ID);
				continue;
			}
			for (String block : e.value().split("\\s+")) {
				if (block.isEmpty()) continue;
				Rule rule = rule(id, block);
				if (rule != null) rules.add(rule);
			}
		}
		return new BlockIdRules(List.copyOf(rules), List.copyOf(warnings));
	}

	private static Rule rule(int id, String block) {
		if (block.startsWith("#")) {
			String name = block.substring(1);
			int colon = name.indexOf(':');
			String namespace = colon < 0 ? "minecraft" : name.substring(0, colon);
			String path = colon < 0 ? name : name.substring(colon + 1);
			return path.isEmpty() ? null : new Rule(id, namespace, path, Map.of(), true);
		}
		String[] parts = block.split(":");
		int at = 0;
		String namespace = "minecraft";
		if (parts.length >= 2 && !parts[1].contains("=")) namespace = parts[at++];
		String path = parts[at++];
		if (path.isEmpty() || path.contains("=")) return null;
		Map<String, Set<String>> properties = new LinkedHashMap<>();
		for (; at < parts.length; at++) {
			int eq = parts[at].indexOf('=');
			if (eq <= 0) continue;
			Set<String> values = properties.computeIfAbsent(parts[at].substring(0, eq), k -> new LinkedHashSet<>());
			for (String v : parts[at].substring(eq + 1).split(",")) if (!v.isEmpty()) values.add(v);
		}
		return new Rule(id, namespace, path, properties);
	}
}
