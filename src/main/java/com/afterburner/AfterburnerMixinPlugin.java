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
			Map.entry("UnihexPackMixin", Features.PACKED_UNIFONT),
			Map.entry("UnihexGlyphAccess", Features.PACKED_UNIFONT),
			Map.entry("SharedChunkSweepMixin", Features.SHARED_CHUNK_PACKETS),
			Map.entry("BiomeTemperatureMixin", Features.DIRECT_TEMPERATURE),
			Map.entry("UniformLightLoadMixin", Features.UNIFORM_LIGHT),
			Map.entry("UniformLightPacketMixin", Features.UNIFORM_LIGHT),
			Map.entry("StructureStartMixin", Features.PARALLEL_WORLDGEN),
			Map.entry("CompiledSectionMeshMixin", Features.FACE_CULLING),
			Map.entry("LevelRendererMixin", Features.FACE_CULLING),
			Map.entry("TranslucencyPointOfViewAccessor", Features.FACE_CULLING),
			Map.entry("SectionCompilerMixin", Features.CHUNK_BATCHING),
			Map.entry("SectionResultsMixin", Features.CHUNK_BATCHING),
			Map.entry("TerrainAtlasMixin", Features.CHUNK_BATCHING),
			Map.entry("OffscreenBuildMixin", Features.OFFSCREEN_BUILDS),
			Map.entry("OffscreenSectionMixin", Features.OFFSCREEN_BUILDS),
			Map.entry("OcclusionSectionMixin", Features.OCCLUSION_CULLING),
			Map.entry("EntityOcclusionMixin", Features.ENTITY_CULLING),
			Map.entry("BlockEntityOcclusionMixin", Features.ENTITY_CULLING),
			Map.entry("FilteringShortcutMixin", Features.FAST_FILTERING),
			Map.entry("LeafCullingMixin", Features.LEAF_CULLING),
			Map.entry("BiomeBlendMixin", Features.FAST_BIOME_BLEND),
			Map.entry("BiomeMemoCompileMixin", Features.FAST_BIOME_BLEND),
			Map.entry("LightMemoMixin", Features.SMOOTH_LIGHT_CACHE),
			Map.entry("LightMemoCompileMixin", Features.SMOOTH_LIGHT_CACHE),
			Map.entry("ModelBlockRendererAccessor", Features.SMOOTH_LIGHT_CACHE),
			Map.entry("OcclusionRayMixin", Features.FAST_VISIBILITY),
			Map.entry("SectionToNodeMapAccessor", Features.FAST_VISIBILITY),
			Map.entry("ParticleCullingMixin", Features.FAST_PARTICLES),
			Map.entry("ParticleAccessor", Features.FAST_PARTICLES),
			Map.entry("ParticleFrameMixin", Features.FAST_PARTICLES),
			Map.entry("SeenSectionMixin", Features.FAST_PARTICLES),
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
			Map.entry("SeenOverlayMixin", Features.VISIBLE_ANIMATIONS),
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
			Map.entry("VoxelShapeMixin", Features.FAST_COLLISIONS),
			Map.entry("EntityCollisionsMixin", Features.FAST_COLLISIONS),
			Map.entry("EntitySectionMixin", Features.FAST_COLLISIONS),
			Map.entry("EntitySectionStorageMixin", Features.FAST_ENTITY_SEARCH),
			Map.entry("RandomTickSectionMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandomTickChunkMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandomTickLevelMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandomTickMaskMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("RandValueAccessor", Features.FAST_CHUNK_TICKS),
			Map.entry("TickerCleanupMixin", Features.TICKER_CLEANUP),
			Map.entry("PlainRandomEntityMixin", Features.PLAIN_RANDOM),
			Map.entry("PlainRandomLevelMixin", Features.PLAIN_RANDOM),
			Map.entry("TicketStorageMixin", Features.FAST_CHUNK_TICKS),
			Map.entry("BrainMixin", Features.FAST_MOB_AI),
			Map.entry("GateBehaviorMixin", Features.FAST_MOB_AI),
			Map.entry("MoveToBlockGoalMixin", Features.FAST_MOB_AI),
			Map.entry("PoiManagerMixin", Features.FAST_MOB_AI),
			Map.entry("SectionStorageMixin", Features.FAST_MOB_AI),
			Map.entry("GoalSelectorMixin", Features.FAST_MOB_TICKS),
			Map.entry("MobTicksEntityMixin", Features.FAST_MOB_TICKS),
			Map.entry("MobTicksLivingMixin", Features.FAST_MOB_TICKS),
			Map.entry("TrackingRangeMixin", Features.FAST_MOB_TICKS),
			Map.entry("HopperSectionMixin", Features.FAST_HOPPERS),
			Map.entry("HopperSearchMixin", Features.FAST_HOPPERS),
			Map.entry("NaturalSpawnerMixin", Features.FAST_SPAWNING),
			Map.entry("SpawnCostMixin", Features.FAST_SPAWNING),
			Map.entry("TbPlayerAdvancementsMixin", Features.FAST_INVENTORY_TRIGGER),
			Map.entry("TbListenersMixin", Features.FAST_INVENTORY_TRIGGER),
			Map.entry("TbInventoryTriggerMixin", Features.FAST_INVENTORY_TRIGGER),
			Map.entry("EaLevelMixin", Features.SPAWN_CENSUS),
			Map.entry("EaLookupMixin", Features.SPAWN_CENSUS),
			Map.entry("EaCensusMixin", Features.SPAWN_CENSUS),
			Map.entry("EaSpawnStateInvoker", Features.SPAWN_CENSUS),
			Map.entry("EaCalcMixin", Features.SPAWN_CENSUS),
			Map.entry("EaMobCountsMixin", Features.SPAWN_CENSUS),
			Map.entry("SpawnCostAccessor", Features.FAST_SPAWNING),
			Map.entry("SpawnBiomesMixin", Features.FAST_SPAWNING),
			Map.entry("SpawnBiomesReadMixin", Features.FAST_SPAWNING),
			Map.entry("JigsawPlacementMixin", Features.FAST_STRUCTURES),
			Map.entry("JigsawPlacerMixin", Features.FAST_STRUCTURES),
			Map.entry("BulkSectionAccessMixin", Features.FAST_ORES),
			Map.entry("WaAquiferColumnMixin", Features.FAST_AQUIFER),
			Map.entry("SurfaceBiomeMixin", Features.FAST_SURFACE),
			Map.entry("SurfaceContextMixin", Features.FAST_SURFACE),
			Map.entry("BiomeManagerAccessor", Features.FAST_SURFACE),
			Map.entry("BzSurfaceStartMixin", Features.BIOME_ZOOM_CACHE),
			Map.entry("WcSurfaceTimeMixin", Features.FAST_SURFACE),
			Map.entry("WcSurfaceReachMixin", Features.SURFACE_REACH),
			Map.entry("SurfaceLevelMixin", Features.SURFACE_REACH),
			Map.entry("AquiferScratchMixin", Features.FAST_AQUIFER),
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
			Map.entry("ServerExplosionMixin", Features.FAST_EXPLOSIONS),
			Map.entry("EntityCalculatorAccessor", Features.FAST_EXPLOSIONS),
			Map.entry("WireEvaluatorMixin", Features.FAST_REDSTONE),
			Map.entry("WireSignalMixin", Features.FAST_REDSTONE),
			Map.entry("RedstoneWireAccessor", Features.FAST_REDSTONE),
			Map.entry("PalettedContainerMixin", Features.LEAN_SECTIONS),
			Map.entry("LeanStatesMixin", Features.LEAN_STATES),
			Map.entry("StateHolderAccessor", Features.LEAN_STATES),
			Map.entry("BlockShapesMixin", Features.SHARED_SHAPES),
			Map.entry("BlockSupportMixin", Features.FAST_BLOCK_SETUP),
			Map.entry("RingStateMixin", Features.LAZY_RINGS),
			Map.entry("RingPlacementMixin", Features.LAZY_RINGS),
			Map.entry("RingNearestMixin", Features.LAZY_RINGS),
			Map.entry("VoxelShapeAccessor", Features.SHARED_SHAPES),
			Map.entry("BitSetShapeAccessor", Features.SHARED_SHAPES),
			Map.entry("BuildCopyMixin", Features.BUILD_COPIES),
			Map.entry("WorkerPriorityMixin", Features.WORKER_PRIORITY),
			Map.entry("SpriteCapMixin", Features.TEXTURE_CAP),
			Map.entry("SpriteSourceListMixin", Features.TEXTURE_CAP),
			Map.entry("SpriteLoaderCapMixin", Features.TEXTURE_CAP),
			Map.entry("MipmapGeneratorMixin", Features.FAST_MIPMAPS),
			Map.entry("ParallelMipmapsMixin", Features.PARALLEL_MIPMAPS),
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
			Map.entry("HopperSleepMixin", Features.IDLE_HOPPERS),
			Map.entry("HopperSleepSeenMixin", Features.IDLE_HOPPERS),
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
			Map.entry("FluidWallMixin", Features.FAST_FLUIDS),
			Map.entry("BrewingSleepMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("SleepReloadMixin", Features.IDLE_BLOCK_ENTITIES),
			Map.entry("TrackerRangeMixin", Features.FAST_TRACKING),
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
			Map.entry("ItemDimensionMixin", Features.DIMENSION_ITEMS),
			Map.entry("ChunkLinkHelloMixin", Features.CHUNK_LINK),
			Map.entry("HeightmapScanAccessor", Features.LINK_HEIGHTMAPS),
			Map.entry("ChunkLinkCodecMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkFrameCodecMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkWaitMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkEncodeMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkStoreMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkReceiveMixin", Features.CHUNK_LINK),
			Map.entry("ChunkLinkLevelMixin", Features.CHUNK_CACHE),
			Map.entry("ClickNowMixin", Features.INPUT_AT_PRESS),
			Map.entry("ClickNowKeyMixin", Features.INPUT_AT_PRESS),
			Map.entry("SlowLinkViewMixin", Features.SLOW_LINKS),
			Map.entry("SlowLinkPackMixin", Features.SLOW_LINKS),
			Map.entry("FarEntityUpdatesMixin", Features.FAR_ENTITY_UPDATES),
			Map.entry("TrackedSeenAccessor", Features.FAR_ENTITY_UPDATES),
			Map.entry("PacketMeterMixin", Features.NET_METER),
			Map.entry("KeepAlivePacketMixin", Features.ACCURATE_PING),
			Map.entry("AccuratePingMixin", Features.ACCURATE_PING),
			Map.entry("PingerSpeedMixin", Features.SERVER_LIST_SPEED),
			Map.entry("PingPoolMixin", Features.SERVER_LIST_SPEED),
			Map.entry("ResolverAccessor", Features.SERVER_LIST_SPEED),
			Map.entry("WireMeterMixin", Features.NET_METER),
			Map.entry("WeDeflateMixin", Features.REGION_DEFLATE_REUSE),
			Map.entry("GpuHintTitleMixin", Features.GPU_HINT),
			Map.entry("RbShadowMixin", Features.ENTITY_SHADOW_CACHE),
			Map.entry("RbBlockEpochMixin", Features.ENTITY_SHADOW_CACHE),
			Map.entry("RbQuadDrawMixin", Features.QUAD_PARTICLE_SCRATCH),
			Map.entry("RbQuadRotationMixin", Features.QUAD_PARTICLE_SCRATCH),
			Map.entry("RbRainColumnsMixin", Features.RAIN_COLUMN_CACHE),
			Map.entry("RbItemCopiesMixin", Features.ITEM_COPY_COUNT),
			Map.entry("DirtyScanMixin", Features.FAST_DIRTY_SCAN),
			Map.entry("DirtyStateMixin", Features.FAST_DIRTY_SCAN),
			Map.entry("CompressedAtlasMixin", Features.COMPRESSED_ATLAS),
			Map.entry("CompressedDeviceMixin", Features.COMPRESSED_ATLAS),
			Map.entry("AtlasAnimationMixin", Features.COMPRESSED_ATLAS),
			Map.entry("SpriteImagesAccessor", Features.COMPRESSED_ATLAS),
			Map.entry("AnimatedTextureAccessor", Features.COMPRESSED_ATLAS),
			Map.entry("ModelCullSubmitMixin", Features.MODEL_FACE_CULLING),
			Map.entry("CubeCullMixin", Features.MODEL_FACE_CULLING),
			Map.entry("VbBufferMixin", Features.VERTEX_BULK),
			Map.entry("VbQuadMixin", Features.VERTEX_BULK),
			Map.entry("ReFogCullMixin", Features.FOG_SECTION_CULL),
			Map.entry("ReFogRendererAccessor", Features.FOG_SECTION_CULL),
			Map.entry("ReFogSetMixin", Features.FOG_SECTION_CULL),
			Map.entry("SingleClearMixin", Features.SINGLE_CLEAR),
			Map.entry("SingleClearCoverMixin", Features.SINGLE_CLEAR),
			Map.entry("SingleClearFlushMixin", Features.SINGLE_CLEAR),
			Map.entry("LowResBlurMixin", Features.LOWRES_BLUR),
			Map.entry("SignEmptyLineMixin", Features.SIGN_EMPTY_LINES),
			Map.entry("ChestBakeMixin", Features.BAKED_CHESTS),
			Map.entry("ChestLidMixin", Features.BAKED_CHESTS),
			Map.entry("EnderChestLidMixin", Features.BAKED_CHESTS),
			Map.entry("ShulkerLidMixin", Features.BAKED_CHESTS),
			Map.entry("BellStillMixin", Features.BAKED_CHESTS),
			Map.entry("ChestAtlasMixin", Features.BAKED_CHESTS),
			Map.entry("PotStillMixin", Features.BAKED_CHESTS),
			Map.entry("PotWobbleEndMixin", Features.BAKED_CHESTS),
			Map.entry("ChestLidControllerMixin", Features.BAKED_CHESTS),
			Map.entry("ChestBreakMixin", Features.BAKED_CHESTS),
			Map.entry("OutlineHalfMixin", Features.HALF_OUTLINE),
			Map.entry("OutlineSmoothMixin", Features.HALF_OUTLINE),
			Map.entry("OutlineBlurMixin", Features.HALF_OUTLINE),
			Map.entry("RaMenuFreezeMixin", Features.MENU_FREEZE),
			Map.entry("RaBlurAccessor", Features.MENU_FREEZE),
			Map.entry("LoadingScreenCapMixin", Features.LOADING_SCREEN_CAP),
			Map.entry("LoadingMapMixin", Features.FAST_GUI),
			Map.entry("ChunkFadeSkipMixin", Features.CHUNK_FADE_SKIP),
			Map.entry("VertexFogMixin", Features.VERTEX_FOG),
			Map.entry("AnimationSteppedMixin", Features.STEPPED_ANIMATIONS),
			Map.entry("PanoramaReleaseMixin", Features.GPU_IDLE_MEMORY),
			Map.entry("PanoramaFrameMixin", Features.GPU_IDLE_MEMORY),
			Map.entry("LazyShadersMixin", Features.LAZY_SHADERS),
			Map.entry("ProgramShareMixin", Features.LAZY_SHADERS),
			Map.entry("SharedProgramMixin", Features.LAZY_SHADERS),
			Map.entry("SpriteFreeMixin", Features.SPRITE_PIXELS_FREED),
			Map.entry("SpriteFreeAtlasMixin", Features.SPRITE_PIXELS_FREED),
			Map.entry("RcTextOrderMixin", Features.TEXT_CACHE),
			Map.entry("RcTextPrepareMixin", Features.TEXT_CACHE),
			Map.entry("RcFontResetMixin", Features.TEXT_CACHE),
			Map.entry("AnimationSlowMixin", Features.SLOW_BIG_ANIMATIONS),
			Map.entry("LaLightQueueMixin", Features.FAST_LIGHT_QUEUE),
			Map.entry("LaLightBatchMixin", Features.FAST_LIGHT_QUEUE),
			Map.entry("LaChunkCacheLightMixin", Features.FAST_LIGHT_QUEUE),
			Map.entry("LaSkyFillMixin", Features.FAST_LIGHT),
			Map.entry("TaStatsSaveMixin", Features.SKIP_UNCHANGED_SAVES),
			Map.entry("TaAdvancementsSaveMixin", Features.SKIP_UNCHANGED_SAVES),
			Map.entry("TaTicketStorageMixin", Features.QUIET_TICKETS),
			Map.entry("TaEagerCapMixin", Features.EAGER_SAVE_CAP),
			Map.entry("RegionRepairMixin", Features.REGION_REPAIR),
			Map.entry("ReLightEngineAccessor", Features.LIGHT_REFS),
			Map.entry("ReLightStorageAccessor", Features.LIGHT_REFS),
			Map.entry("ReVisibleMapAccessor", Features.LIGHT_REFS),
			Map.entry("ReSkyMapAccessor", Features.LIGHT_REFS),
			Map.entry("EaNearestSensorMixin", Features.LAZY_NEAREST_SORT),
			Map.entry("SectionGridMixin", Features.SECTION_STATE_GRID),
			Map.entry("ScEntityMixin", Features.BOX_COLLIDE),
			Map.entry("ScShapeCellMixin", Features.BOX_COLLIDE),
			Map.entry("EpTagBindMixin", Features.ENTITY_CHECKS),
			Map.entry("EpClimbStateMixin", Features.ENTITY_CHECKS),
			Map.entry("EpClimbMixin", Features.ENTITY_CHECKS),
			Map.entry("EpWallMixin", Features.ENTITY_CHECKS),
			Map.entry("EpPushMixin", Features.ENTITY_CHECKS),
			Map.entry("TcChunkTicksMixin", Features.COMPACT_CHUNK_TICKS),
			Map.entry("TcPrecipitationMixin", Features.FAST_PRECIPITATION),
			Map.entry("XaExposureMixin", Features.FAST_EXPOSURE),
			Map.entry("XaDropsMixin", Features.FAST_EXPLOSION_DROPS),
			Map.entry("XaStackCollectorAccessor", Features.FAST_EXPLOSION_DROPS),
			Map.entry("XaTntCacheMixin", Features.RESTING_TNT),
			Map.entry("XaTntCollideMixin", Features.RESTING_TNT),
			Map.entry("RwNeighborPosMixin", Features.NEIGHBOR_POS),
			Map.entry("RsComparatorMixin", Features.COMPARATOR_READ),
			Map.entry("RsWireUpdateMixin", Features.WIRE_UPDATE_ORDER),
			Map.entry("RsOutputSignalMixin", Features.OUTPUT_SIGNAL_SKIP),
			Map.entry("EdgeSignalMixin", Features.EDGE_SIGNAL_DEFER),
			Map.entry("EdgeSignalTickMixin", Features.EDGE_SIGNAL_DEFER),
			Map.entry("RsSectionVersionMixin", Features.WIRE_MEMO),
			Map.entry("RfLightBudgetMixin", Features.LIGHT_BUDGET),
			Map.entry("RfPacketBudgetMixin", Features.PACKET_BUDGET),
			Map.entry("RfPacketEntryAccessor", Features.PACKET_BUDGET),
			Map.entry("RfExplosionPickMixin", Features.FAST_EXPLOSION_PICK),
			Map.entry("RfExplosionSoundMixin", Features.EXPLOSION_SOUND_CAP),
			Map.entry("SectionVersionMixin", Features.SECTION_COPY_REUSE),
			Map.entry("SectionCopyMixin", Features.SECTION_COPY_REUSE),
			Map.entry("NaPackableMixin", Features.SHARED_BROADCAST),
			Map.entry("NaBroadcastMixin", Features.SHARED_BROADCAST),
			Map.entry("NaNoCopyMixin", Features.PACK_NO_COPY),
			Map.entry("ChunkOrderMixin", Features.CHUNK_ORDER),
			Map.entry("SlowLinkPacingMixin", Features.SLOW_LINK_PACING),
			Map.entry("SlowParticlesMixin", Features.SLOW_PARTICLES),
			Map.entry("NlLightResendMixin", Features.LIGHT_RESEND),
			Map.entry("NlLightForgetMixin", Features.LIGHT_RESEND),
			Map.entry("NlLightSendMixin", Features.LIGHT_RESEND),
			Map.entry("NlLightSameMixin", Features.LIGHT_SAME_SKIP),
			Map.entry("NbEntityPackableMixin", Features.SHARED_ENTITY_PACKETS),
			Map.entry("NbEntityBroadcastMixin", Features.SHARED_ENTITY_PACKETS),
			Map.entry("NbRegistrySyncMixin", Features.REGISTRY_SYNC_CACHE),
			Map.entry("NbRegistryVersionMixin", Features.REGISTRY_SYNC_CACHE),
			Map.entry("NcPackHashMixin", Features.PACK_HASH_SIDECAR),
			Map.entry("FluidIdleMixin", Features.FAST_COLLISIONS));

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
		if (OpalCompat.skips(name)) return false;
		if (name.equals("PurescalePacingMixin")) return Platform.isModLoaded("purescale");
		if (name.equals("CubeCullMixin")) return Features.MODEL_FACE_CULLING.enabled() || Features.CUBE_CORNERS.enabled() || Features.VERTEX_BULK.enabled();
		if (name.equals("RbBlockEpochMixin")) return Features.ENTITY_SHADOW_CACHE.enabled() || Features.RAIN_COLUMN_CACHE.enabled();
		if (name.equals("HopperItemSectionMixin")) return Features.HOPPER_CACHE.enabled() || Features.FAST_ITEM_MERGE.enabled();
		if (name.equals("SleepReloadMixin")) return Features.IDLE_BLOCK_ENTITIES.enabled() || Features.IDLE_HOPPERS.enabled();
		if (name.equals("LevelEntitiesAccessor") || name.equals("LevelEntityGetterAdapterAccessor")) {
			return Features.FAST_COLLISIONS.enabled() || Features.FAST_HOPPERS.enabled() || Features.HOPPER_CACHE.enabled() || Features.FAST_ITEM_MERGE.enabled();
		}
		Features feature = MIXINS.get(name);
		if ((feature == Features.COMPACT_VERTICES || feature == Features.OCCLUSION_CULLING || feature == Features.ENTITY_CULLING
				|| feature == Features.TRANSLUCENT_CULLING)
				&& !Features.CHUNK_BATCHING.enabled()) {
			return false;
		}
		if (feature == Features.ENTITY_CULLING && !Features.OCCLUSION_CULLING.enabled()) return false;
		return feature == null || feature.enabled();
	}

	@Override
	public void onLoad(String mixinPackage) {
		JitDirectives.install("mixin plugin");
		if (!MixinFailures.STRICT) Mixins.registerErrorHandlerClass(AfterburnerErrorHandler.class.getName());
		MixinHooks.register();
		if (Platform.isModLoaded("vectors") && Features.FAST_FILTERING.enabled() && System.getProperty("vector.experimental.rgss") == null) {
			System.setProperty("vector.experimental.rgss", "false");
		}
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
