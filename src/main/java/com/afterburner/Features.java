package com.afterburner;

import java.util.ArrayList;
import java.util.List;

public enum Features {
	FACE_CULLING("faceCulling", "face culling", Group.RENDER, "sodium", "embeddium", "rubidium"),
	TRANSLUCENT_CULLING("translucentCulling", "translucent face culling", Group.RENDER, "sodium", "embeddium", "rubidium"),
	LEAF_CULLING("leafCulling", "leaf culling", Group.RENDER, "moreculling", "cullleaves", "cull-less-leaves"),
	DRAW_PREP("drawPrep", "faster draw prep", Group.RENDER, "sodium", "embeddium", "rubidium"),
	CHUNK_BATCHING("chunkBatching", "batched chunk drawing", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_DIRTY_SCAN("fastDirtyScan", "faster chunk update checks", Group.RENDER, "sodium", "embeddium", "rubidium"),
	COMPACT_VERTICES("compactVertices", "smaller chunk vertices", Group.RENDER, "sodium", "embeddium", "rubidium"),
	OFFSCREEN_BUILDS("offscreenBuilds", "off-screen chunk building", Group.RENDER, "sodium", "embeddium", "rubidium"),
	LIGHT_BUDGET("lightBudget", "light updates paced to a time budget (off by default: not yet checked in a real client)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	PACKET_BUDGET("packetBudget", "server packets paced to a time budget (off by default: not yet checked in a real client)", Group.NETWORK) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_EXPLOSION_PICK("fastExplosionPick", "faster explosion particle picks", Group.RENDER),
	EXPLOSION_SOUND_CAP("explosionSoundCap", "explosion sound cap per tick (off by default: fewer sounds in chain reactions)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	OCCLUSION_CULLING("occlusionCulling", "occlusion culling", Group.RENDER, "sodium", "iris", "embeddium", "rubidium", "oculus"),
	PACK_OCCLUSION("packOcclusion", "occlusion culling under shader packs", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	ENTITY_CULLING("entityCulling", "entity culling", Group.RENDER, "sodium", "iris", "entityculling", "embeddium", "rubidium", "oculus"),
	FAST_FILTERING("fastFiltering", "cheaper texture filtering", Group.RENDER),
	TEXT_CACHE("textCache", "remembered text layout (off by default: not yet checked in a real client)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	HALF_OUTLINE("halfOutline", "half-size glow outline (softer edges, off by default)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	LOADING_SCREEN_CAP("loadingScreenCap", "loading screen held to 30 FPS", Group.RENDER),
	MENU_FREEZE("menuFreeze", "still world behind blurred menus (off by default: it stops moving behind the blur)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	SINGLE_CLEAR("singleClear", "single screen clear per frame (off by default: not yet checked in a game)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	CHUNK_FADE_SKIP("chunkFadeSkip", "skip finished chunk fade-in", Group.RENDER, "sodium", "iris", "embeddium", "rubidium", "oculus"),
	VERTEX_FOG("vertexFog", "fog worked out per corner, not per pixel (off by default: fog looks slightly different)", Group.RENDER, "sodium", "iris", "embeddium", "rubidium", "oculus") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	VISIBLE_ANIMATIONS("visibleAnimations", "visible-only animations", Group.RENDER, "sodium", "embeddium", "rubidium"),
	STEPPED_ANIMATIONS("steppedAnimations", "stepped animations (off by default: no blending between frames)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	SLOW_BIG_ANIMATIONS("slowBigAnimations", "half-rate fading for big textures (off by default: coarser fade)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	COMPRESSED_ATLAS("compressedAtlas", "compressed block atlas for big resource packs (off by default: lossy)", Group.MEMORY, "sodium", "iris", "embeddium", "rubidium", "oculus", "canvas") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_BIOME_BLEND("fastBiomeBlend", "faster biome blending", Group.RENDER, "sodium", "embeddium", "rubidium"),
	LIGHT_REFS("lightRefs", "light read once per chunk build (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FOG_SECTION_CULL("fogSectionCull", "skip chunk sections hidden in thick fog (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	SMOOTH_LIGHT_CACHE("smoothLightCache", "bigger smooth lighting cache", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_VISIBILITY("fastVisibility", "faster visibility updates", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_PARTICLES("fastParticles", "faster particles", Group.RENDER, "sodium", "embeddium", "rubidium"),
	ENTITY_SHADOW_CACHE("entityShadowCache", "entity shadow cache (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	QUAD_PARTICLE_SCRATCH("quadParticleScratch", "particle quads without per-particle objects (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	RAIN_COLUMN_CACHE("rainColumnCache", "rain column cache (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	ITEM_COPY_COUNT("itemCopyCount", "count dropped item copies (off by default: only a counter)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	CHUNK_BUFFERS("chunkBuffers", "smaller chunk buffers", Group.MEMORY, "sodium", "embeddium", "rubidium"),
	BUILD_COPIES("buildCopies", "freed chunk build copies", Group.MEMORY, "sodium", "embeddium", "rubidium"),
	SECTION_COPY_REUSE("sectionCopyReuse", "reused chunk build copies (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	MODEL_FACE_CULLING("modelFaceCulling", "skip back faces of entity models (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	MEMORY_TRIM("memoryTrim", "memory trim", Group.MEMORY),
	LAZY_SHADERS("lazyShaders", "unused shaders skipped", Group.MEMORY),
	IDLE_SHADER_COMPILER("idleShaderCompiler", "shader compiler memory let go when idle (on by default with under 6 GB of RAM)", Group.MEMORY) {
		@Override
		public boolean defaultOn() {
			return com.afterburner.memory.LowRam.ACTIVE;
		}
	},
	PACKED_UNIFONT("packedUnifont", "fallback font glyphs packed", Group.MEMORY),
	GPU_IDLE_MEMORY("gpuIdleMemory", "idle graphics memory freed", Group.MEMORY),
	SPRITE_PIXELS_FREED("spritePixelsFreed", "sprite pixels freed after the atlas is built (off by default: not yet tried with other mods)", Group.MEMORY) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	TEXTURE_CAP("textureCap", "texture size cap for high-resolution packs", Group.MEMORY),
	PARALLEL_WORLDGEN("parallelWorldgen", "parallel worldgen", Group.WORLD, "c2me"),
	FAST_LIGHT("fastLight", "faster lighting", Group.WORLD, "scalablelux", "starlight", "moonrise", "phosphor"),
	FAST_LIGHT_QUEUE("fastLightQueue", "cheaper light queue", Group.WORLD, "scalablelux", "starlight", "moonrise", "phosphor", "c2me"),
	LIGHT_SNAPSHOTS("lightSnapshots", "cheaper light snapshots", Group.WORLD, "scalablelux", "starlight", "moonrise", "phosphor"),
	SAVE_BUFFERS("saveBuffers", "reused chunk save buffers", Group.WORLD, "lithium", "moonrise", "c2me", "radium", "canary"),
	SKIP_UNCHANGED_SAVES("skipUnchangedSaves", "skip saving unchanged player files", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	QUIET_TICKETS("quietTickets", "no needless ticket and clock saves", Group.WORLD),
	EAGER_SAVE_CAP("eagerSaveCap", "cap on eager chunk saves while behind (off by default: no measured gain)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_COLLISIONS("fastCollisions", "faster collisions", Group.WORLD, "lithium", "radium", "canary"),
	FAST_ENTITY_SEARCH("fastEntitySearch", "faster entity searches", Group.WORLD, "lithium", "moonrise", "radium", "canary"),
	FAST_CHUNK_TICKS("fastChunkTicks", "faster chunk ticks", Group.WORLD, "lithium", "moonrise", "radium", "canary"),
	COMPACT_CHUNK_TICKS("compactChunkTicks", "compact scheduled tick storage", Group.WORLD, "lithium", "radium", "canary"),
	FAST_PRECIPITATION("fastPrecipitation", "cheaper precipitation tries", Group.WORLD, "lithium", "radium", "canary"),
	FAST_MOB_AI("fastMobAi", "faster mob AI", Group.WORLD, "lithium", "radium", "canary"),
	SPAWN_LISTS("spawnLists", "cached spawn lists per biome", Group.WORLD),
	MOB_MEMORY_MASK("mobMemoryMask", "memory-mask behavior skipping (off by default: no measured gain)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_MOB_TICKS("fastMobTicks", "cheaper mob ticks", Group.WORLD, "lithium", "radium", "canary"),
	FAST_INVENTORY_TRIGGER("fastInventoryTrigger", "faster inventory advancement checks", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_HOPPERS("fastHoppers", "faster hoppers", Group.WORLD, "lithium", "radium", "canary"),
	FAST_SPAWNING("fastSpawning", "faster mob spawning", Group.WORLD, "lithium", "radium", "canary"),
	SPAWN_CENSUS("spawnCensus", "kept mob count for spawning (off by default: no measured gain)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	LAZY_NEAREST_SORT("lazyNearestSort", "lazy nearby-mob sorting (off by default: no measured gain)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_STRUCTURES("fastStructures", "faster structure layout", Group.WORLD, "structure_layout_optimizer"),
	FAST_ORES("fastOres", "faster ore placement", Group.WORLD),
	REUSED_DENSITY_BUFFERS("reusedDensityBuffers", "reused terrain noise buffers", Group.WORLD, "c2me"),
	SECTION_STATE_GRID("sectionStateGrid", "block array per chunk build", Group.RENDER, "sodium", "embeddium", "rubidium"),
	FAST_NOISE("fastNoise", "faster terrain noise", Group.WORLD, "c2me", "noisium"),
	FAST_FILL("fastFill", "faster terrain fill", Group.WORLD),
	FAST_AQUIFER("fastAquifer", "cheaper aquifers", Group.WORLD, "c2me"),
	FAST_SURFACE("fastSurface", "faster surface layer", Group.WORLD),
	BOX_COLLIDE("boxCollide", "collisions without shape objects", Group.WORLD, "lithium", "radium", "canary"),
	ALLOC_CUTS("allocCuts", "fewer short-lived objects in world generation (off by default: exact and about 45% less garbage per chunk, but no clear CPU gain)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	BIOME_ZOOM_CACHE("biomeZoomCache", "cached biome zoom (off by default: exact, gain not clearly measurable)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_BIOME_SEARCH("fastBiomeSearch", "faster biome search", Group.WORLD, "c2me"),
	SURFACE_REACH("surfaceReach", "fewer surface rule checks", Group.WORLD),
	SURFACE_PREFILL("surfacePrefill", "deep layer filled once (off by default: exact by design, not measured yet)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	LAZY_REGION_ATTRIBUTES("lazyRegionAttributes", "region attributes built when first read", Group.WORLD),
	BIOME_FILTER_SKIP("biomeFilterSkip", "feature biome checks skipped where every nearby biome has the feature (off by default: exact by design, not measured yet)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	TAG_MASKS("tagMasks", "tag checks without hashing (off by default: exact by design, not measured yet)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	PARKED_TICKS("parkedTicks", "parked scheduled ticks", Group.WORLD, "lithium", "moonrise", "c2me", "radium", "canary"),
	ENTITY_CHECKS("entityChecks", "cheaper climbing, in-wall and push checks", Group.WORLD, "lithium", "radium", "canary"),
	FLUID_MEMO("fluidMemo", "entities remember a fluid check until something around them changes", Group.WORLD, "lithium", "radium", "canary"),
	MOVING_INERT("movingInert", "walking mobs skip the block-effects step in empty surroundings", Group.WORLD, "lithium", "radium", "canary"),
	IDLE_BLOCK_ENTITIES("idleBlockEntities", "sleeping idle furnaces", Group.WORLD, "lithium", "radium", "canary"),
	TICKER_CLEANUP("tickerCleanup", "faster block entity cleanup", Group.WORLD, "lithium", "moonrise", "radium", "canary"),
	IDLE_HOPPERS("idleHoppers", "sleeping idle hoppers", Group.WORLD, "lithium", "radium", "canary"),
	FAST_EXPLOSIONS("fastExplosions", "faster explosions", Group.WORLD, "lithium", "radium", "canary"),
	FAST_EXPOSURE("fastExposure", "faster explosion exposure", Group.WORLD, "lithium", "radium", "canary"),
	FAST_EXPLOSION_DROPS("fastExplosionDrops", "faster explosion drops", Group.WORLD, "lithium", "radium", "canary"),
	RESTING_TNT("restingTnt", "resting primed TNT remembers its collision answer (off by default)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	FAST_REDSTONE("fastRedstone", "faster redstone dust", Group.WORLD, "lithium", "alternate-current", "radium", "canary"),
	WIRE_MEMO_NEAR("wireMemoNear", "redstone dust memo ignores changes far from the dust", Group.WORLD, "lithium", "alternate-current", "radium", "canary"),
	NEIGHBOR_POS("neighborPos", "block updates reuse one position for blocks that ignore them (off by default: slower)", Group.WORLD, "lithium", "alternate-current", "radium", "canary") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	COMPARATOR_READ("comparatorRead", "comparators read their input once", Group.WORLD, "lithium", "radium", "canary"),
	WIRE_UPDATE_ORDER("wireUpdateOrder", "redstone dust updates without a position set (off by default: no change in tick time)", Group.WORLD, "lithium", "alternate-current", "radium", "canary") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	EDGE_SIGNAL_DEFER("edgeSignalDefer", "comparator updates wait for unfinished chunks instead of freezing the server", Group.WORLD),
	OUTPUT_SIGNAL_SKIP("outputSignalSkip", "containers skip the comparator look-around when there is none (off by default: no gain)", Group.WORLD, "lithium", "radium", "canary") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	WIRE_MEMO("wireMemo", "redstone dust remembers its power until something around it changes", Group.WORLD, "lithium", "alternate-current", "radium", "canary"),
	FAST_FLUIDS("fastFluids", "faster water and lava flow", Group.WORLD, "lithium", "radium", "canary"),
	PLAIN_RANDOM("plainRandom", "plain random numbers", Group.WORLD, "moonrise"),
	HOPPER_CACHE("hopperCache", "hopper container cache", Group.WORLD, "lithium", "radium", "canary"),
	FAST_PATHFINDING("fastPathfinding", "faster pathfinding", Group.WORLD, "lithium", "radium", "canary"),
	VERTEX_BULK("vertexBulk", "bulk vertex writes for entity models and quads", Group.RENDER, "sodium", "iris", "embeddium"),
	CUBE_CORNERS("cubeCorners", "entity model corners moved once (off by default: no measurable gain)", Group.RENDER, "sodium", "embeddium", "rubidium") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	MODEL_TRUE_EYE("modelTrueEye", "skip back faces while view bobbing (off by default: not yet checked in a real client)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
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
	SHARED_BROADCAST("sharedBroadcast", "shared multi-player packet compression", Group.WORLD, "krypton", "viaversion", "viabackwards", "viaforge"),
	PACK_NO_COPY("packNoCopy", "pack packets without a copy", Group.WORLD, "krypton", "velocity"),
	IDLE_TEMPLATES("idleTemplates", "let go of unused structure pieces (on by default with under 6 GB of RAM)", Group.WORLD, "modernfix") {
		@Override
		public boolean defaultOn() {
			return com.afterburner.memory.LowRam.ACTIVE;
		}
	},
	UNIFORM_LIGHT("uniformLight", "full sky light kept without its array", Group.WORLD, "moonrise", "starlight", "scalablelux"),
	DIRECT_TEMPERATURE("directTemperature", "biome temperature without a per-thread cache", Group.WORLD, "lithium"),
	FORGE_HOPPERS("forgeHoppers", "hoppers see full chests", Group.WORLD),
	FAST_FLUID_PUSH("fastFluidPush", "cheaper fluid pushing", Group.WORLD),
	QUIET_EVENTS("quietEvents", "skip events no mod listens to", Group.WORLD),
	SHARED_SHAPES("sharedShapes", "shared block shapes", Group.WORLD, "ferritecore", "modernfix"),
	FAST_BLOCK_SETUP("fastBlockSetup", "faster block setup at startup", Group.WORLD),
	LAZY_RINGS("lazyRings", "stronghold search only when needed", Group.WORLD),
	LEAN_SECTIONS("leanSections", "leaner chunk sections", Group.WORLD, "ferritecore", "lithium", "moonrise", "radium", "canary", "c2me", "modernfix"),
	ACCURATE_PING("accuratePing", "accurate ping", Group.WORLD),
	SLOW_LINKS("slowLinks", "smaller view for slow connections", Group.WORLD),
	CHUNK_ORDER("chunkOrder", "send chunks in front of the player first", Group.WORLD),
	SLOW_LINK_PACING("slowLinkPacing", "pace chunks for slow connections by what is still unsent", Group.WORLD),
	FAR_ENTITY_UPDATES("farEntityUpdates", "far entities updated less often for slow connections (off by default: far mobs move in bigger steps)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	STILL_POSITIONS("stillPositions", "no repeated position for entities that stand still", Group.WORLD),
	ENTITY_MOTION_DROP("entityMotionDrop", "skip motion packets of ordinary mobs (off by default: not tried with a real game yet)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	SLOW_PARTICLES("slowParticles", "fewer server particles for slow connections (off by default: fewer effects)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	LINK_HEIGHTMAPS("linkHeightmaps", "leave heightmaps out of link chunks (off by default: not tried with a real game yet)", Group.NETWORK) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	NET_METER("netMeter", "per-player network meter (/afterburner net)", Group.WORLD),
	LIGHT_RESEND("lightResend", "leave unchanged light out of light packets", Group.NETWORK) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	LIGHT_SAME_SKIP("lightSameSkip", "skip rebuilds for repeated light (off by default: not tried in a real game yet)", Group.NETWORK) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	SHARED_ENTITY_PACKETS("sharedEntityPackets", "shared entity packet compression (off by default: no measured gain)", Group.NETWORK, "krypton", "viaversion", "viabackwards", "viaforge") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	REGISTRY_SYNC_CACHE("registrySyncCache", "cached registry sync on join", Group.NETWORK),
	PACK_HASH_SIDECAR("packHashSidecar", "skip re-hashing cached server packs (off by default: not byte-proof)", Group.NETWORK) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	REGION_REPAIR("regionRepair", "rebuild damaged region file entries (off by default: switch on for a broken world)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	REGION_DEFLATE_REUSE("regionDeflateReuse", "reused region file compressor", Group.WORLD),
	FAST_REGION_DEFLATE("fastRegionDeflate", "cheaper region file compression (on with 2 cores or fewer: world files ~12% bigger)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return Runtime.getRuntime().availableProcessors() <= 2;
		}
	},
	FAST_MIPMAPS("fastMipmaps", "faster texture mipmaps", Group.OTHER),
	PARALLEL_MIPMAPS("parallelMipmaps", "mipmaps made in parallel", Group.OTHER),
	WORKER_PRIORITY("workerPriority", "lower worker priority", Group.OTHER),
	LOWRES_BLUR("lowresBlur", "half size menu blur (off by default: a slightly softer blur)", Group.RENDER) {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	SIGN_EMPTY_LINES("signEmptyLines", "empty sign lines skipped", Group.RENDER),
	BAKED_CHESTS("bakedChests", "closed chests, shulker boxes, bells and pots drawn with the terrain (off by default: not yet checked in a real client)", Group.RENDER, "sodium", "embeddium", "rubidium", "fastchest") {
		@Override
		public boolean defaultOn() {
			return false;
		}
	},
	UNFOCUSED_FPS("unfocusedFps", "lower frame rate behind other windows", Group.OTHER),
	FAST_GUI("fastGui", "faster GUI layering", Group.OTHER),
	SERVER_LIST_SPEED("serverListSpeed", "faster server list refresh", Group.OTHER),
	GPU_HINT("gpuHint", "note when a faster graphics card sits idle", Group.OTHER),
	INPUT_AT_PRESS("inputAtPress", "act on clicks at once", Group.NETWORK),
	CHUNK_LINK("chunkLink", "smaller chunks between Afterburner games and servers (slow connections)", Group.NETWORK),
	CHUNK_CACHE("chunkCache", "keep chunks from Afterburner servers for next time", Group.NETWORK),
	CHUNK_SECTIONS("chunkSections", "keep chunks by section, so a changed chunk costs little", Group.NETWORK);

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
		if (name == null && OpalCompat.replaces(key, group)) name = OpalCompat.name();
		this.replacedBy = name;
	}

	static {
		boolean all = !Boolean.getBoolean("afterburner.disable");
		for (Features f : values()) {
			String flag = System.getProperty("afterburner." + f.key);
			boolean on = all && f.replacedBy == null && (flag != null ? !"false".equalsIgnoreCase(flag) : Settings.get(f));
			f.enabled = on;
		}
		for (boolean changed = true; changed; ) {
			changed = false;
			for (Features f : values()) {
				if (f.enabled && f.needs() != null && !f.needs().enabled) {
					f.enabled = false;
					changed = true;
				}
			}
		}
		for (Features f : values()) f.active = f.enabled;
	}

	public Features needs() {
		return switch (this) {
			case ENTITY_CULLING, PACK_OCCLUSION -> OCCLUSION_CULLING;
			case CHUNK_SECTIONS -> CHUNK_CACHE;
			case BOX_COLLIDE -> FAST_COLLISIONS;
			case ALLOC_CUTS -> FAST_NOISE;
			case BIOME_ZOOM_CACHE -> FAST_SURFACE;
			case SURFACE_PREFILL -> FAST_FILL;
			case ENTITY_SHADOW_CACHE, RAIN_COLUMN_CACHE -> FAST_PARTICLES;
			case FLUID_MEMO, MOVING_INERT -> FAST_COLLISIONS;
			case CHUNK_CACHE, LINK_HEIGHTMAPS -> CHUNK_LINK;
			case WIRE_MEMO -> FAST_REDSTONE;
			case WIRE_MEMO_NEAR -> WIRE_MEMO;
			case FAST_REGION_DEFLATE -> REGION_DEFLATE_REUSE;
			case SPAWN_CENSUS -> FAST_SPAWNING;
			case SLOW_LINK_PACING, FAR_ENTITY_UPDATES, SLOW_PARTICLES -> SLOW_LINKS;
			case MODEL_TRUE_EYE -> MODEL_FACE_CULLING;
			case SHARED_BROADCAST -> SHARED_CHUNK_COMPRESSION;
			case LIGHT_REFS -> SMOOTH_LIGHT_CACHE;
			case SHARED_ENTITY_PACKETS -> SHARED_CHUNK_COMPRESSION;
			case COMPACT_VERTICES, OCCLUSION_CULLING, TRANSLUCENT_CULLING, VISIBLE_ANIMATIONS -> CHUNK_BATCHING;
			case SHARED_CHUNK_COMPRESSION -> SHARED_CHUNK_PACKETS;
			case MOB_MEMORY_MASK -> FAST_MOB_AI;
			case SPAWN_LISTS -> FAST_SPAWNING;
			default -> null;
		};
	}

	public boolean defaultOn() {
		if (this == CHUNK_LINK) return !Platform.isClient();
		if (this == CHUNK_SECTIONS) return false;
		if (this == SPAWN_LISTS) return false;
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
		return this == OCCLUSION_CULLING || this == ENTITY_CULLING || this == PACK_OCCLUSION;
	}

	public void setActive(boolean on) {
		if (live()) active = on && enabled;
	}

	public boolean inThisBuild() {
		return this != FAST_FLUID_PUSH && this != FORGE_HOPPERS;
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
