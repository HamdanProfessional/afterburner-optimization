package com.afterburner;

public enum Features {
	UNFOCUSED_FPS("unfocusedFps", "lower frame rate behind other windows", Group.OTHER),
	MEMORY_TRIM("memoryTrim", "give unused memory back while paused or in the background", Group.MEMORY),
	LEAF_CULLING("leafCulling", "leaf culling", Group.RENDER, "optifine", "betterfoliage"),
	FAST_PARTICLES("fastParticles", "particles off screen not drawn", Group.RENDER, "optifine"),
	FAST_BIOME_BLEND("fastBiomeBlend", "faster biome colour blending", Group.RENDER, "optifine"),
	SMOOTH_LIGHT_CACHE("smoothLightCache", "light cache for chunk builds", Group.RENDER, "optifine"),
	FAST_EXPLOSIONS("fastExplosions", "faster explosions", Group.WORLD),
	FAST_NOISE("fastNoise", "faster terrain noise", Group.WORLD),
	FAST_GAME_RULES("fastGameRules", "quicker game rule reads", Group.WORLD),
	PLAIN_RANDOM("plainRandom", "plain random numbers", Group.WORLD),
	FAST_PRECIPITATION("fastPrecipitation", "cheaper freeze and snow tries", Group.WORLD),
	COMPARATOR_READ("comparatorRead", "comparators read their input once", Group.WORLD),
	FAST_REDSTONE("fastRedstone", "faster redstone dust", Group.WORLD),
	TICKER_CLEANUP("tickerCleanup", "faster block entity cleanup", Group.WORLD),
	LAZY_NEAREST_SORT("lazyNearestSort", "nearest target without a full sort", Group.WORLD),
	ENTITY_CHECKS("entityChecks", "cheaper push checks", Group.WORLD),
	REGION_DEFLATE_REUSE("regionDeflateReuse", "reused region file compressor", Group.WORLD),
	FAST_REGION_DEFLATE("fastRegionDeflate", "cheaper region file compression (on with 2 cores or fewer: world files ~12% bigger)", Group.WORLD) {
		@Override
		public boolean defaultOn() {
			return Runtime.getRuntime().availableProcessors() <= 2;
		}
	},
	IDLE_TEMPLATES("idleTemplates", "let go of unused structure pieces (on by default with under 6 GB of RAM)", Group.MEMORY) {
		@Override
		public boolean defaultOn() {
			return LowRam.ACTIVE;
		}
	},
	FAST_COMPRESSION("fastCompression", "cheaper packet compression", Group.NETWORK),
	PACK_NO_COPY("packNoCopy", "pack packets without a copy", Group.NETWORK),
	WORKER_PRIORITY("workerPriority", "lower chunk builder priority", Group.OTHER),
	SIGN_EMPTY_LINES("signEmptyLines", "empty sign lines skipped", Group.RENDER),
	SPAWN_CENSUS("spawnCensus", "one walk over the entities to count mobs for spawning, not one per mob kind", Group.WORLD),
	FAST_SPAWNING("fastSpawning", "spawn tries find structures (swamp huts, monuments, fortresses) by place, not by a walk over all of them", Group.WORLD),
	FAST_HOPPERS("fastHoppers", "hoppers skip searching for minecarts with items where there are none", Group.WORLD),
	HOPPER_CACHE("hopperCache", "hoppers skip searching for dropped items where there are none", Group.WORLD),
	FAST_ITEM_MERGE("fastItemMerge", "dropped items skip looking for others to merge with when none are near", Group.WORLD),
	FAST_COLLISIONS("fastCollisions", "faster collision checks for moving entities", Group.WORLD),
	FAST_PATHFINDING("fastPathfinding", "faster pathfinding", Group.WORLD),
	FAST_MOB_AI("fastMobAi", "faster mob AI", Group.WORLD),
	FAST_MOB_TICKS("fastMobTicks", "cheaper mob ticks", Group.WORLD),
	FAST_LIGHT("fastLight", "faster light updates", Group.WORLD),
	FAST_FLUIDS("fastFluids", "faster water and lava flow", Group.WORLD),
	FLUID_MEMO("fluidMemo", "entities remember a fluid check until something around them changes", Group.WORLD),
	SHARED_CHUNK_PACKETS("sharedChunkPackets", "shared chunk packets", Group.WORLD, "antixray", "anti_xray", "anti-xray", "orebfuscator"),
	SHARED_CHUNK_COMPRESSION("sharedChunkCompression", "shared chunk packet compression", Group.WORLD, "viaversion", "viabackwards", "viaforge"),
	SHARED_BROADCAST("sharedBroadcast", "shared multi-player packet compression", Group.WORLD, "viaversion", "viabackwards", "viaforge"),
	;

	public enum Group {
		RENDER, MEMORY, WORLD, NETWORK, OTHER
	}

	public final String key;
	public final String description;
	public final Group group;
	private final String[] mods;
	private Boolean on;

	Features(String key, String description, Group group, String... mods) {
		this.key = key;
		this.description = description;
		this.group = group;
		this.mods = mods;
	}

	public boolean defaultOn() {
		return true;
	}

	public String conflict() {
		for (String mod : mods) {
			if (ModScan.present(mod)) return mod;
		}
		return null;
	}

	public Features needs() {
		switch (this) {
			case FAST_REGION_DEFLATE:
				return REGION_DEFLATE_REUSE;
			case SHARED_CHUNK_COMPRESSION:
				return SHARED_CHUNK_PACKETS;
			case SHARED_BROADCAST:
				return SHARED_CHUNK_COMPRESSION;
			default:
				return null;
		}
	}

	public boolean enabled() {
		Boolean result = on;
		if (result == null) {
			Features need = needs();
			result = !Boolean.getBoolean("afterburner.disable") && Config.get().enabled(this) && conflict() == null
					&& (need == null || need.enabled());
			on = result;
		}
		return result;
	}
}
