package com.afterburner;

import java.util.ArrayList;
import java.util.List;

public enum Features {
	FACE_CULLING("faceCulling", "face culling", Group.RENDER, "sodium", "embeddium", "rubidium"),
	TRANSLUCENT_CULLING("translucentCulling", "translucent face culling", Group.RENDER, "sodium", "embeddium", "rubidium"),
	LEAF_CULLING("leafCulling", "leaf culling", Group.RENDER, "moreculling", "cullleaves", "cull-less-leaves"),
	DRAW_PREP("drawPrep", "faster draw prep", Group.RENDER, "sodium", "embeddium", "rubidium"),
	CHUNK_BATCHING("chunkBatching", "batched chunk drawing", Group.RENDER, "sodium", "embeddium", "rubidium"),
	COMPACT_VERTICES("compactVertices", "smaller chunk vertices", Group.RENDER, "sodium", "embeddium", "rubidium"),
	OFFSCREEN_BUILDS("offscreenBuilds", "off-screen chunk building", Group.RENDER, "sodium", "embeddium", "rubidium"),
	OCCLUSION_CULLING("occlusionCulling", "occlusion culling", Group.RENDER, "sodium", "iris", "embeddium", "rubidium", "oculus"),
	ENTITY_CULLING("entityCulling", "entity culling", Group.RENDER, "sodium", "iris", "entityculling", "embeddium", "rubidium", "oculus"),
	FAST_FILTERING("fastFiltering", "cheaper texture filtering", Group.RENDER),
	VISIBLE_ANIMATIONS("visibleAnimations", "visible-only animations", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_BIOME_BLEND("fastBiomeBlend", "faster biome blending", Group.RENDER, "sodium", "embeddium", "rubidium"),
	SMOOTH_LIGHT_CACHE("smoothLightCache", "bigger smooth lighting cache", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_VISIBILITY("fastVisibility", "faster visibility updates", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_PARTICLES("fastParticles", "faster particles", Group.RENDER, "sodium", "embeddium", "rubidium"),
	CHUNK_BUFFERS("chunkBuffers", "smaller chunk buffers", Group.MEMORY, "sodium", "embeddium", "rubidium"),
	BUILD_COPIES("buildCopies", "freed chunk build copies", Group.MEMORY, "sodium", "embeddium", "rubidium"),
	MEMORY_TRIM("memoryTrim", "memory trim", Group.MEMORY),
	PARALLEL_WORLDGEN("parallelWorldgen", "parallel worldgen", Group.WORLD, "c2me"),
	FAST_LIGHT("fastLight", "faster lighting", Group.WORLD, "scalablelux", "starlight", "moonrise", "phosphor"),
	LIGHT_SNAPSHOTS("lightSnapshots", "cheaper light snapshots", Group.WORLD, "scalablelux", "starlight", "moonrise", "phosphor"),
	SAVE_BUFFERS("saveBuffers", "reused chunk save buffers", Group.WORLD, "lithium", "moonrise", "c2me", "radium", "canary"),
	FAST_COLLISIONS("fastCollisions", "faster collisions", Group.WORLD, "lithium", "radium", "canary"),
	FAST_ENTITY_SEARCH("fastEntitySearch", "faster entity searches", Group.WORLD, "lithium", "moonrise", "radium", "canary"),
	FAST_CHUNK_TICKS("fastChunkTicks", "faster chunk ticks", Group.WORLD, "lithium", "moonrise", "radium", "canary"),
	FAST_MOB_AI("fastMobAi", "faster mob AI", Group.WORLD, "lithium", "radium", "canary"),
	FAST_MOB_TICKS("fastMobTicks", "cheaper mob ticks", Group.WORLD, "lithium", "radium", "canary"),
	FAST_HOPPERS("fastHoppers", "faster hoppers", Group.WORLD, "lithium", "radium", "canary"),
	FAST_SPAWNING("fastSpawning", "faster mob spawning", Group.WORLD, "lithium", "radium", "canary"),
	FAST_STRUCTURES("fastStructures", "faster structure layout", Group.WORLD, "structure_layout_optimizer"),
	FAST_ORES("fastOres", "faster ore placement", Group.WORLD),
	FAST_BIOME_SEARCH("fastBiomeSearch", "faster biome search", Group.WORLD, "c2me"),
	PARKED_TICKS("parkedTicks", "parked scheduled ticks", Group.WORLD, "lithium", "moonrise", "c2me", "radium", "canary"),
	IDLE_BLOCK_ENTITIES("idleBlockEntities", "sleeping idle furnaces", Group.WORLD, "lithium", "radium", "canary"),
	TICKER_CLEANUP("tickerCleanup", "faster block entity cleanup", Group.WORLD, "lithium", "moonrise", "radium", "canary"),
	IDLE_HOPPERS("idleHoppers", "sleeping idle hoppers", Group.WORLD, "lithium", "radium", "canary"),
	FAST_EXPLOSIONS("fastExplosions", "faster explosions", Group.WORLD, "lithium", "radium", "canary"),
	FAST_REDSTONE("fastRedstone", "faster redstone dust", Group.WORLD, "lithium", "alternate-current", "radium", "canary"),
	FAST_FLUIDS("fastFluids", "faster water and lava flow", Group.WORLD, "lithium", "radium", "canary"),
	HOPPER_CACHE("hopperCache", "hopper container cache", Group.WORLD, "lithium", "radium", "canary"),
	FAST_PATHFINDING("fastPathfinding", "faster pathfinding", Group.WORLD, "lithium", "radium", "canary"),
	ASYNC_STRUCTURE_SEARCH("asyncStructureSearch", "off-thread structure search", Group.WORLD, "async_locator", "asynclocator"),
	FAST_TRACKING("fastTracking", "cheaper entity tracking", Group.WORLD, "moonrise"),
	FAST_ITEM_MERGE("fastItemMerge", "cheaper item merging", Group.WORLD, "lithium", "radium", "canary"),
	FAR_MOB_AI("farMobAi", "slower AI for mobs far from players (off by default: changes how they act)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	DIMENSION_ITEMS("dimensionItems", "dropped items by dimension: lifetime and merge range (off by default: changes how long items last)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_COMPRESSION("fastCompression", "cheaper packet compression", Group.WORLD, "krypton", "velocity"),
	SHARED_CHUNK_PACKETS("sharedChunkPackets", "shared chunk packets", Group.WORLD, "moonrise", "antixray", "anti_xray", "anti-xray"),
	SHARED_CHUNK_COMPRESSION("sharedChunkCompression", "shared chunk packet compression", Group.WORLD, "krypton", "viaversion", "viabackwards", "viaforge"),
	IDLE_TEMPLATES("idleTemplates", "let go of unused structure pieces (off by default: pays off with structure mods)", Group.WORLD, "modernfix") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FORGE_HOPPERS("forgeHoppers", "hoppers see full chests", Group.WORLD),
	QUIET_EVENTS("quietEvents", "skip events no mod listens to", Group.WORLD),
	SHARED_SHAPES("sharedShapes", "shared block shapes", Group.WORLD, "ferritecore", "modernfix"),
	LEAN_SECTIONS("leanSections", "leaner chunk sections", Group.WORLD, "ferritecore", "lithium", "moonrise", "radium", "canary", "c2me", "modernfix"),
	LEAN_STATES("leanStates", "leaner block states", Group.WORLD, "ferritecore", "modernfix"),
	SLOW_LINKS("slowLinks", "smaller view for slow connections", Group.WORLD),
	NET_METER("netMeter", "per-player network meter (/afterburner net)", Group.WORLD),
	WORKER_PRIORITY("workerPriority", "lower worker priority", Group.OTHER),
	UNFOCUSED_FPS("unfocusedFps", "lower frame rate behind other windows", Group.OTHER),
	FAST_GUI("fastGui", "faster GUI layering", Group.OTHER),
	INPUT_AT_PRESS("inputAtPress", "act on clicks at once", Group.NETWORK),
	CHUNK_LINK("chunkLink", "smaller chunks between Afterburner games and servers (slow connections)", Group.NETWORK),
	CHUNK_CACHE("chunkCache", "keep chunks from Afterburner servers for next time", Group.NETWORK);

	public enum Group {
		RENDER("Rendering", "client"),
		MEMORY("Memory", "client"),
		WORLD("World and server", "server and client"),
		OTHER("Other", "client"),
		NETWORK("Network", "server and client");

		public final String title;
		public final String side;

		Group(String title, String side) {
			this.title = title;
			this.side = side;
		}
	}

	private final String key;
	private final String label;
	private final Group group;
	private final String replacedBy;
	private boolean enabled;
	private volatile boolean active;

	Features(String key, String label, Group group, String... replacedBy) {
		this.key = key;
		this.label = label;
		this.group = group;
		String name = null;
		for (String mod : replacedBy) {
			if (name == null) name = Platform.modName(mod);
		}
		this.replacedBy = name;
	}

	static {
		boolean all = !Boolean.getBoolean("afterburner.disable");
		for (Features f : values()) {
			String flag = System.getProperty("afterburner." + f.key);
			boolean on = all && f.replacedBy == null && (flag != null ? !"false".equalsIgnoreCase(flag) : Settings.get(f));
			f.enabled = on;
		}
		for (Features f : values()) {
			if (f.needs() != null && !f.needs().enabled) f.enabled = false;
			f.active = f.enabled;
		}
	}

	public Features needs() {
		return switch (this) {
			case ENTITY_CULLING -> OCCLUSION_CULLING;
			case CHUNK_CACHE -> CHUNK_LINK;
			case COMPACT_VERTICES, OCCLUSION_CULLING, TRANSLUCENT_CULLING, VISIBLE_ANIMATIONS -> CHUNK_BATCHING;
			case SHARED_CHUNK_COMPRESSION -> SHARED_CHUNK_PACKETS;
			default -> null;
		};
	}

	public boolean defaultOn() {
		if (this == CHUNK_LINK) return !Platform.isClient();
		return !Mobile.ACTIVE || this != OCCLUSION_CULLING && this != ENTITY_CULLING;
	}

	public boolean forced() {
		return Boolean.getBoolean("afterburner.disable") || System.getProperty("afterburner." + key) != null;
	}

	public boolean enabled() {
		return enabled;
	}

	public boolean active() {
		return active;
	}

	public boolean live() {
		return this == OCCLUSION_CULLING || this == ENTITY_CULLING;
	}

	public void setActive(boolean on) {
		if (live()) active = on && enabled;
	}

	public String key() {
		return key;
	}

	public String label() {
		return label;
	}

	public Group group() {
		return group;
	}

	public String replacedBy() {
		return replacedBy;
	}

	public static String summary() {
		List<String> parts = new ArrayList<>();
		for (Features f : values()) parts.add(f.label + (f.active ? " on" : " off"));
		return String.join(", ", parts);
	}
}
