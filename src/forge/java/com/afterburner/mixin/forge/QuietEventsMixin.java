package com.afterburner.mixin.forge;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.event.Listened;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EventHooks.class)
public abstract class QuietEventsMixin {
	@Inject(method = "fireEntityTickPost", at = @At("HEAD"), cancellable = true)
	private static void afterburner$entityTick(Entity entity, CallbackInfo ci) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.ENTITY_TICK_POST)) ci.cancel();
	}

	@Inject(method = "checkMobDespawn", at = @At("HEAD"), cancellable = true)
	private static void afterburner$despawn(Mob mob, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.DESPAWN)) cir.setReturnValue(false);
	}

	@Inject(method = "getPotentialSpawns", at = @At("HEAD"), cancellable = true)
	private static void afterburner$potentialSpawns(LevelAccessor level, MobCategory category, BlockPos pos, WeightedList<MobSpawnSettings.SpawnerData> oldList,
			CallbackInfoReturnable<WeightedList<MobSpawnSettings.SpawnerData>> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.POTENTIAL_SPAWNS)) cir.setReturnValue(oldList);
	}

	@Inject(method = "checkSpawnPlacements", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPlacement(EntityType<?> entityType, ServerLevelAccessor level, EntitySpawnReason spawnType, BlockPos pos, RandomSource random,
			boolean defaultResult, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.SPAWN_PLACEMENT)) cir.setReturnValue(defaultResult);
	}

	@Inject(method = "checkSpawnPosition", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPosition(Mob mob, ServerLevelAccessor level, EntitySpawnReason spawnType, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.SPAWN_POSITION)) cir.setReturnValue(mob.checkSpawnRules(level, spawnType) && mob.checkSpawnObstruction(level));
	}

	@Inject(method = "getMaxSpawnClusterSize", at = @At("HEAD"), cancellable = true)
	private static void afterburner$clusterSize(Mob entity, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.CLUSTER_SIZE)) cir.setReturnValue(entity.getMaxSpawnClusterSize());
	}

	@Inject(method = "canEntityGrief", at = @At("HEAD"), cancellable = true)
	private static void afterburner$mobGriefing(ServerLevel level, @Nullable Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.MOB_GRIEFING)) cir.setReturnValue(level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING));
	}

	@Inject(method = "canCreateFluidSource", at = @At("HEAD"), cancellable = true)
	private static void afterburner$fluidSource(ServerLevel level, BlockPos pos, BlockState state, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.FLUID_SOURCE)) cir.setReturnValue(state.getFluidState().canConvertToSource(level, pos));
	}

	@Inject(method = "onLivingHeal", at = @At("HEAD"), cancellable = true)
	private static void afterburner$heal(LivingEntity entity, float amount, CallbackInfoReturnable<Float> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.HEAL)) cir.setReturnValue(amount);
	}

	@Inject(method = "getItemBurnTime", at = @At("HEAD"), cancellable = true)
	private static void afterburner$burnTime(ItemStack itemStack, int burnTime, @Nullable RecipeType<?> recipeType, FuelValues fuelValues, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.BURN_TIME)) cir.setReturnValue(burnTime);
	}
}
