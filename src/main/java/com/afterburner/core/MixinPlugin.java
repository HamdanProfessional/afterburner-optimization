package com.afterburner.core;

import com.afterburner.Features;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class MixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LogManager.getLogger("Afterburner");
	private static final Map<String, Features> MIXINS = new HashMap<>();

	static {
		MIXINS.put("UnfocusedFpsMixin", Features.UNFOCUSED_FPS);
		MIXINS.put("LeafCullingMixin", Features.LEAF_CULLING);
		MIXINS.put("ParticleCullingMixin", Features.FAST_PARTICLES);
		MIXINS.put("ExplosionMixin", Features.FAST_EXPLOSIONS);
		MIXINS.put("OverworldNoiseMixin", Features.FAST_NOISE);
		MIXINS.put("NetherNoiseMixin", Features.FAST_NOISE);
		MIXINS.put("EndNoiseMixin", Features.FAST_NOISE);
		MIXINS.put("NoiseOctavesAccessor", Features.FAST_NOISE);
		MIXINS.put("NoiseImprovedAccessor", Features.FAST_NOISE);
		MIXINS.put("ParticleAccessor", Features.FAST_PARTICLES);
		MIXINS.put("ClippingHelperAccessor", Features.FAST_PARTICLES);
		MIXINS.put("GameRulesMixin", Features.FAST_GAME_RULES);
		MIXINS.put("WorldRandomMixin", Features.PLAIN_RANDOM);
		MIXINS.put("EntityRandomMixin", Features.PLAIN_RANDOM);
		MIXINS.put("PrecipitationMixin", Features.FAST_PRECIPITATION);
		MIXINS.put("ComparatorReadMixin", Features.COMPARATOR_READ);
		MIXINS.put("WirePowerMixin", Features.FAST_REDSTONE);
		MIXINS.put("TickerCleanupMixin", Features.TICKER_CLEANUP);
		MIXINS.put("NearestTargetMixin", Features.LAZY_NEAREST_SORT);
		MIXINS.put("SorterAccessor", Features.LAZY_NEAREST_SORT);
		MIXINS.put("PushTeamMixin", Features.ENTITY_CHECKS);
		MIXINS.put("RegionDeflateMixin", Features.REGION_DEFLATE_REUSE);
		MIXINS.put("IdleTemplatesMixin", Features.IDLE_TEMPLATES);
		MIXINS.put("CompressionLevelMixin", Features.FAST_COMPRESSION);
		MIXINS.put("PackNoCopyMixin", Features.PACK_NO_COPY);
		MIXINS.put("WorkerPriorityMixin", Features.WORKER_PRIORITY);
		MIXINS.put("SignEmptyLinesMixin", Features.SIGN_EMPTY_LINES);
		MIXINS.put("SpawnCountMixin", Features.SPAWN_CENSUS);
		MIXINS.put("SpawnRoundMixin", Features.SPAWN_CENSUS);
		MIXINS.put("StructureIndexMixin", Features.FAST_SPAWNING);
		MIXINS.put("HopperCartSearchMixin", Features.FAST_HOPPERS);
		MIXINS.put("HopperItemSearchMixin", Features.HOPPER_CACHE);
		MIXINS.put("ItemMergeMixin", Features.FAST_ITEM_MERGE);
		MIXINS.put("CollisionEntitiesMixin", Features.FAST_COLLISIONS);
		MIXINS.put("CollisionBlocksMixin", Features.FAST_COLLISIONS);
		MIXINS.put("FluidChecksMixin", Features.FAST_COLLISIONS);
		MIXINS.put("CollisionEventsMixin", Features.FAST_COLLISIONS);
		MIXINS.put("PathNeighboursMixin", Features.FAST_PATHFINDING);
		MIXINS.put("ChunkCacheAccessor", Features.FAST_PATHFINDING);
		MIXINS.put("MoveToBlockSearchMixin", Features.FAST_MOB_AI);
		MIXINS.put("VillageDoorsMixin", Features.FAST_MOB_AI);
		MIXINS.put("WetCheckMixin", Features.FAST_MOB_TICKS);
		MIXINS.put("FluidMemoMixin", Features.FLUID_MEMO);
		MIXINS.put("SharedChunkStampMixin", Features.SHARED_CHUNK_PACKETS);
		MIXINS.put("PackedPacketMixin", Features.SHARED_CHUNK_COMPRESSION);
		MIXINS.put("PackedEncodeMixin", Features.SHARED_CHUNK_COMPRESSION);
		MIXINS.put("PackedCompressMixin", Features.SHARED_CHUNK_COMPRESSION);
		MIXINS.put("PackedBroadcastMixin", Features.SHARED_BROADCAST);
		MIXINS.put("SharedChunkPacketMixin", Features.SHARED_CHUNK_PACKETS);
		MIXINS.put("SharedChunkContentsMixin", Features.SHARED_CHUNK_PACKETS);
		MIXINS.put("FluidMemoItemMixin", Features.FLUID_MEMO);
		MIXINS.put("FluidMemoXPOrbMixin", Features.FLUID_MEMO);
		MIXINS.put("BiomeBlendMixin", Features.FAST_BIOME_BLEND);
		MIXINS.put("LightCacheMixin", Features.SMOOTH_LIGHT_CACHE);
	}

	@Override
	public void onLoad(String mixinPackage) {
		for (Features f : Features.values()) {
			String conflict = f.conflict();
			if (conflict != null) {
				LOGGER.info("Afterburner: {} is off, {} is installed", f.key, conflict);
			} else if (!f.enabled()) {
				LOGGER.info("Afterburner: {} is turned off in the config", f.key);
			}
		}
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		String simple = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		if (simple.equals("SectionCountsMixin")) {
			return Features.FAST_HOPPERS.enabled() || Features.HOPPER_CACHE.enabled() || Features.FAST_ITEM_MERGE.enabled()
					|| Features.FAST_COLLISIONS.enabled();
		}
		if (simple.equals("FluidSpreadMixin")) {
			return Features.FAST_FLUIDS.enabled() || com.afterburner.DevCounters.ON;
		}
		if (simple.equals("LightChunksMixin")) {
			return Features.FAST_LIGHT.enabled() || com.afterburner.DevCounters.ON;
		}
		if (simple.equals("BuildCacheScopeMixin") || simple.equals("BuildCacheViewMixin")) {
			return Features.FAST_BIOME_BLEND.enabled() || Features.SMOOTH_LIGHT_CACHE.enabled()
					|| (simple.equals("BuildCacheScopeMixin") && com.afterburner.DevCounters.ON);
		}
		if (simple.equals("SectionKindsMixin") || simple.equals("StateKindsMixin")) {
			return Features.FAST_COLLISIONS.enabled() || Features.FAST_PATHFINDING.enabled()
					|| Features.FAST_MOB_AI.enabled() || Features.FAST_MOB_TICKS.enabled() || Features.FLUID_MEMO.enabled();
		}
		Features f = MIXINS.get(simple);
		if (f == null) {
			LOGGER.warn("Afterburner: mixin {} belongs to no optimization", simple);
			return true;
		}
		return f.enabled();
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
