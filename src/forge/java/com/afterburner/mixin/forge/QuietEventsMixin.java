package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingPackSizeEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.EnumSet;

@Mixin(ForgeEventFactory.class)
public abstract class QuietEventsMixin {
	@Inject(method = "onLivingTick", at = @At("HEAD"), cancellable = true)
	private static void afterburner$livingTick(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!LivingEvent.LivingTickEvent.BUS.hasListeners()) cir.setReturnValue(false);
	}

	@Inject(method = "canEntityDespawn", at = @At("HEAD"), cancellable = true)
	private static void afterburner$despawn(Mob entity, ServerLevelAccessor level, CallbackInfoReturnable<Result> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!MobSpawnEvent.AllowDespawn.BUS.hasListeners()) cir.setReturnValue(Result.DEFAULT);
	}

	@Inject(method = "getPotentialSpawns", at = @At("HEAD"), cancellable = true)
	private static void afterburner$potentialSpawns(LevelAccessor level, MobCategory category, BlockPos pos, WeightedList<MobSpawnSettings.SpawnerData> oldList,
			CallbackInfoReturnable<WeightedList<MobSpawnSettings.SpawnerData>> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!LevelEvent.PotentialSpawns.BUS.hasListeners()) cir.setReturnValue(oldList);
	}

	@Inject(method = "checkSpawnPlacements", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPlacement(EntityType<?> entityType, ServerLevelAccessor level, EntitySpawnReason spawnType, BlockPos pos, RandomSource random,
			boolean defaultResult, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!MobSpawnEvent.SpawnPlacementCheck.BUS.hasListeners()) cir.setReturnValue(defaultResult);
	}

	@Inject(method = "checkSpawnPosition", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPosition(Mob mob, ServerLevelAccessor level, EntitySpawnReason spawnType, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!MobSpawnEvent.PositionCheck.BUS.hasListeners()) cir.setReturnValue(mob.checkSpawnRules(level, spawnType) && mob.checkSpawnObstruction(level));
	}

	@Inject(method = "getMaxSpawnPackSize", at = @At("HEAD"), cancellable = true)
	private static void afterburner$packSize(Mob entity, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!LivingPackSizeEvent.BUS.hasListeners()) cir.setReturnValue(entity.getMaxSpawnClusterSize());
	}

	@Inject(method = "getMobGriefingEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$mobGriefing(ServerLevel level, @Nullable Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EntityMobGriefingEvent.BUS.hasListeners()) cir.setReturnValue(level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING));
	}

	@Inject(method = "onVanillaGameEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$gameEvent(Level level, Holder<GameEvent> vanillaEvent, Vec3 pos, GameEvent.Context context, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!VanillaGameEvent.BUS.hasListeners()) cir.setReturnValue(false);
	}

	@Inject(method = "onNeighborNotify", at = @At("HEAD"), cancellable = true)
	private static void afterburner$neighborNotify(Level level, BlockPos pos, BlockState state, EnumSet<Direction> notifiedSides, boolean forceRedstoneUpdate,
			CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!BlockEvent.NeighborNotifyEvent.BUS.hasListeners()) cir.setReturnValue(false);
	}

	@Inject(method = "onEntityEnterSection", at = @At("HEAD"), cancellable = true)
	private static void afterburner$enterSection(Entity entity, long packedOldPos, long packedNewPos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EntityEvent.EnteringSection.BUS.hasListeners()) ci.cancel();
	}

	@Inject(method = "canCreateFluidSource", at = @At("HEAD"), cancellable = true)
	private static void afterburner$fluidSource(Level level, BlockPos pos, BlockState state, boolean def, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!BlockEvent.CreateFluidSourceEvent.BUS.hasListeners()) cir.setReturnValue(def);
	}

	@Inject(method = "onLivingHeal", at = @At("HEAD"), cancellable = true)
	private static void afterburner$heal(LivingEntity entity, float amount, CallbackInfoReturnable<Float> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!LivingHealEvent.BUS.hasListeners()) cir.setReturnValue(amount);
	}

	@Inject(method = "getItemBurnTime", at = @At("HEAD"), cancellable = true)
	private static void afterburner$burnTime(ItemStack itemStack, int burnTime, @Nullable RecipeType<?> recipeType, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!FurnaceFuelBurnTimeEvent.BUS.hasListeners()) cir.setReturnValue(burnTime);
	}
}
