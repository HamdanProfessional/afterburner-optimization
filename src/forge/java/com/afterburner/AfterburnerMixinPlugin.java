package com.afterburner;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.throwables.InvalidMixinException;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class AfterburnerMixinPlugin implements IMixinConfigPlugin {
	private static final Map<String, Features> MIXINS = Map.ofEntries(
			Map.entry("ChunkStepMixin", Features.PARALLEL_WORLDGEN),
			Map.entry("ClearableLazyMixin", Features.PARALLEL_WORLDGEN),
			Map.entry("StructureStartMixin", Features.PARALLEL_WORLDGEN),
			Map.entry("TranslucencyPointOfViewAccessor", Features.FACE_CULLING),
			Map.entry("RegionMeshMixin", Features.CHUNK_BATCHING),
			Map.entry("SectionCompilerMixin", Features.CHUNK_BATCHING),
			Map.entry("SectionResultsMixin", Features.CHUNK_BATCHING),
			Map.entry("HeapAffinityMixin", Features.CHUNK_BATCHING),
			Map.entry("WideSectionsMixin", Features.CHUNK_BATCHING),
			Map.entry("TerrainBlocksMixin", Features.CHUNK_BATCHING),
			Map.entry("TerrainAtlasMixin", Features.CHUNK_BATCHING),
			Map.entry("BufferBuilderAccessor", Features.CHUNK_BATCHING),
			Map.entry("OffscreenBuildMixin", Features.OFFSCREEN_BUILDS),
			Map.entry("OffscreenSectionMixin", Features.OFFSCREEN_BUILDS),
			Map.entry("OcclusionSectionMixin", Features.OCCLUSION_CULLING),
			Map.entry("EntityOcclusionMixin", Features.ENTITY_CULLING),
			Map.entry("BlockEntityOcclusionMixin", Features.ENTITY_CULLING),
			Map.entry("TranslucentCentersMixin", Features.TRANSLUCENT_CULLING),
			Map.entry("TranslucentFacingsMixin", Features.TRANSLUCENT_CULLING),
			Map.entry("TranslucentMeshMixin", Features.TRANSLUCENT_CULLING),
			Map.entry("TranslucentSortMixin", Features.TRANSLUCENT_CULLING),
			Map.entry("TranslucentUploadMixin", Features.TRANSLUCENT_CULLING),
			Map.entry("LeafCullingMixin", Features.LEAF_CULLING),
			Map.entry("BiomeBlendMixin", Features.FAST_BIOME_BLEND),
			Map.entry("BiomeMemoCompileMixin", Features.FAST_BIOME_BLEND),
			Map.entry("LightMemoMixin", Features.SMOOTH_LIGHT_CACHE),
			Map.entry("LightMemoCompileMixin", Features.SMOOTH_LIGHT_CACHE),
			Map.entry("BlockModelLighterAccessor", Features.SMOOTH_LIGHT_CACHE),
			Map.entry("OcclusionRayMixin", Features.FAST_VISIBILITY),
			Map.entry("SectionToNodeMapAccessor", Features.FAST_VISIBILITY),
			Map.entry("ViewAreaAccessor", Features.FAST_VISIBILITY),
			Map.entry("ParticleCullingMixin", Features.FAST_PARTICLES),
			Map.entry("ParticleAccessor", Features.FAST_PARTICLES),
			Map.entry("ParticleFrameMixin", Features.FAST_PARTICLES),
			Map.entry("SeenSectionMixin", Features.FAST_PARTICLES),
			Map.entry("OcclusionGraphAccessor", Features.FAST_PARTICLES),
			Map.entry("ParticleLightMixin", Features.FAST_PARTICLES),
			Map.entry("LightEpochMixin", Features.FAST_PARTICLES),
			Map.entry("ChunkEpochMixin", Features.FAST_PARTICLES),
			Map.entry("AnimatedSpriteMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("AnimationSkipMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("AnimatedAtlasMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("AnimationTickMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("AnimatedScanMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("AnimatedResultsMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("AnimatedMeshMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("SeenItemMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("SeenBlockModelMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("SeenMovingBlockMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("SeenFlameMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("SeenScreenEffectMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("SeenGuiSpriteMixin", Features.VISIBLE_ANIMATIONS),
			Map.entry("BlockLightEngineMixin", Features.FAST_LIGHT),
			Map.entry("DataLayerStorageMapMixin", Features.FAST_LIGHT),
			Map.entry("LayerLightSectionStorageMixin", Features.FAST_LIGHT),
			Map.entry("LightEngineMixin", Features.FAST_LIGHT),
			Map.entry("SkyLightEngineMixin", Features.FAST_LIGHT),
			Map.entry("LightSnapshotMixin", Features.LIGHT_SNAPSHOTS),
			Map.entry("LightSnapshotCopyMixin", Features.LIGHT_SNAPSHOTS),
			Map.entry("DataLayerMapAccessor", Features.LIGHT_SNAPSHOTS),
			Map.entry("SaveBuffersMixin", Features.SAVE_BUFFERS),
			Map.entry("BlockCollisionsMixin", Features.FAST_COLLISIONS),
			Map.entry("CollisionKindsSectionMixin", Features.FAST_COLLISIONS),
			Map.entry("RestingItemMixin", Features.FAST_COLLISIONS),
			Map.entry("RestingEffectsMixin", Features.FAST_COLLISIONS),
			Map.entry("MovementAccessor", Features.FAST_COLLISIONS),
			Map.entry("LevelChunkAccessor", Features.FAST_COLLISIONS),
			Map.entry("FluidIdleMixin", Features.FAST_COLLISIONS),
			Map.entry("ItemDimensionMixin", Features.DIMENSION_ITEMS),
			Map.entry("VoxelShapeMixin", Features.FAST_COLLISIONS),
			Map.entry("EntityCollisionsMixin", Features.FAST_COLLISIONS),
			Map.entry("EntitySectionMixin", Features.FAST_COLLISIONS),
			Map.entry("EntitySectionStorageMixin", Features.FAST_ENTITY_SEARCH),
			Map.entry("RandomTickSectionMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandomTickMaskMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandValueAccessor", Features.FAST_CHUNK_TICKS),
			Map.entry("RandomTickChunkMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandomTickLevelMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("TicketStorageMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("BrainMixin", Features.FAST_MOB_AI),
			Map.entry("GateBehaviorMixin", Features.FAST_MOB_AI),
			Map.entry("MoveToBlockGoalMixin", Features.FAST_MOB_AI),
			Map.entry("PoiSectionAccessor", Features.FAST_MOB_AI),
			Map.entry("RemoveBlockGoalAccessor", Features.FAST_MOB_AI),
			Map.entry("LevelEntitiesAccessor", Features.FAST_COLLISIONS),
			Map.entry("LevelEntityGetterAdapterAccessor", Features.FAST_COLLISIONS),
			Map.entry("PoiManagerMixin", Features.FAST_MOB_AI),
			Map.entry("SectionStorageMixin", Features.FAST_MOB_AI),
			Map.entry("GoalSelectorMixin", Features.FAST_MOB_TICKS),
			Map.entry("MobTicksEntityMixin", Features.FAST_MOB_TICKS),
			Map.entry("MobTicksLivingMixin", Features.FAST_MOB_TICKS),
			Map.entry("TrackingRangeMixin", Features.FAST_MOB_TICKS),
			Map.entry("HopperSectionMixin", Features.FAST_HOPPERS),
			Map.entry("HopperSearchMixin", Features.FAST_HOPPERS),
			Map.entry("NaturalSpawnerMixin", Features.FAST_SPAWNING),
			Map.entry("JigsawPlacementMixin", Features.FAST_STRUCTURES),
			Map.entry("JigsawPlacerMixin", Features.FAST_STRUCTURES),
			Map.entry("BulkSectionAccessMixin", Features.FAST_ORES),
			Map.entry("ClimateLeafMixin", Features.FAST_BIOME_SEARCH),
			Map.entry("ClimateListMixin", Features.FAST_BIOME_SEARCH),
			Map.entry("LevelTicksMixin", Features.PARKED_TICKS),
			Map.entry("ServerLevelTicksMixin", Features.PARKED_TICKS),
			Map.entry("ChunkMapTicksMixin", Features.PARKED_TICKS),
			Map.entry("DistanceManagerAccessor", Features.PARKED_TICKS),
			Map.entry("SimulationTrackerMixin", Features.PARKED_TICKS),
			Map.entry("EntityLoadMixin", Features.PARKED_TICKS),
			Map.entry("BlockEntitySleepMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("FurnaceSleepMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("CampfireSleepMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("SleepingTickerMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("TickerCleanupMixin", Features.TICKER_CLEANUP),
			Map.entry("ServerExplosionMixin", Features.FAST_EXPLOSIONS),
			Map.entry("EntityCalculatorAccessor", Features.FAST_EXPLOSIONS),
			Map.entry("WireEvaluatorMixin", Features.FAST_REDSTONE),
			Map.entry("WireSignalMixin", Features.FAST_REDSTONE),
			Map.entry("RedstoneWireAccessor", Features.FAST_REDSTONE),
			Map.entry("PalettedContainerMixin", Features.LEAN_SECTIONS),
			Map.entry("BlockShapesMixin", Features.SHARED_SHAPES),
			Map.entry("VoxelShapeAccessor", Features.SHARED_SHAPES),
			Map.entry("BitSetShapeAccessor", Features.SHARED_SHAPES),
			Map.entry("UberGpuBufferMixin", Features.CHUNK_BUFFERS),
			Map.entry("BuildCopyMixin", Features.BUILD_COPIES),
			Map.entry("ChunkLinkHelloMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkCodecMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkWaitMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkEncodeMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkStoreMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkFrameCodecMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkReceiveMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkLevelMixin", Features.CHUNK_CACHE),
			Map.entry("ClickNowMixin", Features.INPUT_AT_PRESS),
			Map.entry("ClickNowKeyMixin", Features.INPUT_AT_PRESS),
			Map.entry("SlowLinkViewMixin", Features.SLOW_LINKS),
			Map.entry("SlowLinkPackMixin", Features.SLOW_LINKS),
			Map.entry("PacketMeterMixin", Features.NET_METER),
			Map.entry("WireMeterMixin", Features.NET_METER),
			Map.entry("WorkerPriorityMixin", Features.WORKER_PRIORITY),
			Map.entry("UnfocusedFpsMixin", Features.UNFOCUSED_FPS),
			Map.entry("GuiNodeMixin", Features.FAST_GUI),
			Map.entry("GuiOverlapMixin", Features.FAST_GUI),
			Map.entry("PathDangerSectionMixin", Features.FAST_PATHFINDING),
			Map.entry("PathDangerStateMixin", Features.FAST_PATHFINDING),
			Map.entry("PathNeighboursMixin", Features.FAST_PATHFINDING),
			Map.entry("PathRegionAccessor", Features.FAST_PATHFINDING),
			Map.entry("WalkNodeEvaluatorInvoker", Features.FAST_PATHFINDING),
			Map.entry("PathReloadMixin", Features.FAST_PATHFINDING),
			Map.entry("CompressionLevelMixin", Features.FAST_COMPRESSION),
			Map.entry("SharedChunkStampMixin", Features.SHARED_CHUNK_PACKETS),
			Map.entry("SharedChunkPacketMixin", Features.SHARED_CHUNK_PACKETS),
			Map.entry("SharedChunkLightMixin", Features.SHARED_CHUNK_PACKETS),
			Map.entry("SharedChunkLightBatchMixin", Features.SHARED_CHUNK_PACKETS),
			Map.entry("ChunkMapAccessor", Features.SHARED_CHUNK_PACKETS),
			Map.entry("HopperItemSectionMixin", Features.HOPPER_CACHE),
			Map.entry("HopperContainersMixin", Features.HOPPER_CACHE),
			Map.entry("CompoundContainerAccessor", Features.HOPPER_CACHE),
			Map.entry("HandlerMemoryMixin", Features.HOPPER_CACHE),
			Map.entry("HandlerMemoryHopperMixin", Features.HOPPER_CACHE),
			Map.entry("HopperSleepMixin", Features.IDLE_HOPPERS),
			Map.entry("HopperSleepForgeMixin", Features.IDLE_HOPPERS),
			Map.entry("HopperWatchMixin", Features.IDLE_HOPPERS),
			Map.entry("HopperWatchContainerMixin", Features.IDLE_HOPPERS),
			Map.entry("HopperWatchFurnaceMixin", Features.IDLE_HOPPERS),
			Map.entry("HopperWatchBrewingMixin", Features.IDLE_HOPPERS),
			Map.entry("SearchChunkMixin", Features.ASYNC_STRUCTURE_SEARCH),
			Map.entry("SearchManagerMixin", Features.ASYNC_STRUCTURE_SEARCH),
			Map.entry("SearchReferenceMixin", Features.ASYNC_STRUCTURE_SEARCH),
			Map.entry("ServerLevelStructureCheckAccessor", Features.ASYNC_STRUCTURE_SEARCH),
			Map.entry("LocateMixin", Features.ASYNC_STRUCTURE_SEARCH),
			Map.entry("FluidSpreadMixin", Features.FAST_FLUIDS),
			Map.entry("BrewingSleepMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("SleepReloadMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("TrackerRangeMixin", Features.FAST_TRACKING),
			Map.entry("TrackerViewInvoker", Features.FAST_TRACKING),
			Map.entry("ItemMergeMixin", Features.FAST_ITEM_MERGE),
			Map.entry("FarMobGoalsMixin", Features.FAR_MOB_AI),
			Map.entry("FarMobBrainMixin", Features.FAR_MOB_AI),
			Map.entry("TemplateForgetMixin", Features.IDLE_TEMPLATES),
			Map.entry("TemplateEditMixin", Features.IDLE_TEMPLATES),
			Map.entry("TemplateSweepMixin", Features.IDLE_TEMPLATES),
			Map.entry("PackedChunkFieldsMixin", Features.SHARED_CHUNK_COMPRESSION),
			Map.entry("PackedChunkWriteMixin", Features.SHARED_CHUNK_COMPRESSION),
			Map.entry("PackedChunkPackMixin", Features.SHARED_CHUNK_COMPRESSION),
			Map.entry("TemplatePaletteMixin", Features.PARALLEL_WORLDGEN),
			Map.entry("ForgeHopperFullMixin", Features.FORGE_HOPPERS),
			Map.entry("ForgeHopperEjectMixin", Features.FORGE_HOPPERS),
			Map.entry("FluidPushMemoMixin", Features.FAST_FLUID_PUSH),
			Map.entry("QuietEventsMixin", Features.QUIET_EVENTS));

	public static Features featureOf(String mixinSimpleName) {
		return MIXINS.get(mixinSimpleName);
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		String name = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		Features owner = MIXINS.get(name);
		if (owner != null && MixinFailures.failed(owner)) return false;
		if ((name.equals("FpsTargetExtractMixin") || name.equals("FpsTargetFogMixin")) && Platform.isModLoaded("sodium")) {
			return false;
		}
		if (name.equals("HopperItemSectionMixin")) return Features.HOPPER_CACHE.enabled() || Features.FAST_ITEM_MERGE.enabled();
		if (name.equals("SleepReloadMixin")) return Features.IDLE_BLOCK_ENTITIES.enabled() || Features.IDLE_HOPPERS.enabled();
		if (name.equals("LevelEntitiesAccessor") || name.equals("LevelEntityGetterAdapterAccessor")) {
			return Features.FAST_COLLISIONS.enabled() || Features.FAST_HOPPERS.enabled() || Features.HOPPER_CACHE.enabled() || Features.FAST_ITEM_MERGE.enabled();
		}
		Features feature = MIXINS.get(name);
		if ((feature == Features.COMPACT_VERTICES || feature == Features.OCCLUSION_CULLING || feature == Features.ENTITY_CULLING
				|| feature == Features.TRANSLUCENT_CULLING || feature == Features.VISIBLE_ANIMATIONS)
				&& !Features.CHUNK_BATCHING.enabled()) {
			return false;
		}
		if (feature == Features.ENTITY_CULLING && !Features.OCCLUSION_CULLING.enabled()) return false;
		return feature == null || feature.enabled();
	}

	@Override
	public void onLoad(String mixinPackage) {
		if (!MixinFailures.STRICT) Mixins.registerErrorHandlerClass(AfterburnerErrorHandler.class.getName());
		MixinHooks.register();
	}

	@Override
	public String getRefMapperConfig() {
		return null;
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
		if (MixinFailures.FAIL_EARLY != null && mixinClassName.endsWith("." + MixinFailures.FAIL_EARLY)) {
			throw new InvalidMixinException(mixinInfo, "fault injection (afterburner.failMixin)");
		}
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		if (MixinFailures.FAIL_LATE != null && mixinClassName.endsWith("." + MixinFailures.FAIL_LATE)) {
			throw new InvalidMixinException(mixinInfo, "fault injection (afterburner.failMixinLate)");
		}
		MixinHooks.expect(targetClassName, mixinInfo);
	}
}
