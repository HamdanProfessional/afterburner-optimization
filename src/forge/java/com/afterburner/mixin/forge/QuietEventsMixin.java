package com.afterburner.mixin.forge;

import com.afterburner.EventListeners;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandomList;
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
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.Event;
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
		if (!EventListeners.LIVING_TICK.listened()) cir.setReturnValue(false);
	}

	@Inject(method = "canEntityDespawn", at = @At("HEAD"), cancellable = true)
	private static void afterburner$despawn(Mob entity, ServerLevelAccessor level, CallbackInfoReturnable<Event.Result> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.DESPAWN.listened()) cir.setReturnValue(Event.Result.DEFAULT);
	}

	@Inject(method = "getPotentialSpawns", at = @At("HEAD"), cancellable = true)
	private static void afterburner$potentialSpawns(LevelAccessor level, MobCategory category, BlockPos pos, WeightedRandomList<MobSpawnSettings.SpawnerData> oldList,
			CallbackInfoReturnable<WeightedRandomList<MobSpawnSettings.SpawnerData>> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.POTENTIAL_SPAWNS.listened()) cir.setReturnValue(oldList);
	}

	@Inject(method = "checkSpawnPlacements", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPlacement(EntityType<?> entityType, ServerLevelAccessor level, EntitySpawnReason spawnType, BlockPos pos, RandomSource random,
			boolean defaultResult, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.SPAWN_PLACEMENT.listened()) cir.setReturnValue(defaultResult);
	}

	@Inject(method = "checkSpawnPosition", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPosition(Mob mob, ServerLevelAccessor level, EntitySpawnReason spawnType, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.SPAWN_POSITION.listened()) cir.setReturnValue(mob.checkSpawnRules(level, spawnType) && mob.checkSpawnObstruction(level));
	}

	@Inject(method = "getMaxSpawnPackSize", at = @At("HEAD"), cancellable = true)
	private static void afterburner$packSize(Mob entity, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.PACK_SIZE.listened()) cir.setReturnValue(entity.getMaxSpawnClusterSize());
	}

	@Inject(method = "getMobGriefingEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$mobGriefing(ServerLevel level, @Nullable Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.MOB_GRIEFING.listened()) cir.setReturnValue(level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING));
	}

	@Inject(method = "onVanillaGameEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$gameEvent(Level level, Holder<GameEvent> vanillaEvent, Vec3 pos, GameEvent.Context context, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.GAME_EVENT.listened()) cir.setReturnValue(false);
	}

	@Inject(method = "onNeighborNotify", at = @At("HEAD"), cancellable = true)
	private static void afterburner$neighborNotify(Level level, BlockPos pos, BlockState state, EnumSet<Direction> notifiedSides, boolean forceRedstoneUpdate,
			CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.NEIGHBOR_NOTIFY.listened()) cir.setReturnValue(false);
	}

	@Inject(method = "onEntityEnterSection", at = @At("HEAD"), cancellable = true)
	private static void afterburner$enterSection(Entity entity, long packedOldPos, long packedNewPos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.ENTER_SECTION.listened()) ci.cancel();
	}

	@Inject(method = "canCreateFluidSource", at = @At("HEAD"), cancellable = true)
	private static void afterburner$fluidSource(Level level, BlockPos pos, BlockState state, boolean def, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.FLUID_SOURCE.listened()) cir.setReturnValue(def);
	}

	@Inject(method = "onLivingHeal", at = @At("HEAD"), cancellable = true)
	private static void afterburner$heal(LivingEntity entity, float amount, CallbackInfoReturnable<Float> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.HEAL.listened()) cir.setReturnValue(amount);
	}

	@Inject(method = "getItemBurnTime", at = @At("HEAD"), cancellable = true)
	private static void afterburner$burnTime(ItemStack itemStack, int burnTime, @Nullable RecipeType<?> recipeType, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!EventListeners.BURN_TIME.listened()) cir.setReturnValue(burnTime);
	}
}
