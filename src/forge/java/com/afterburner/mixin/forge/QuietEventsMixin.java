package com.afterburner.mixin.forge;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.event.Listened;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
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
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ForgeEventFactory.class)
public abstract class QuietEventsMixin {
	@Inject(method = "onLivingTick", at = @At("HEAD"), cancellable = true)
	private static void afterburner$livingTick(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.LIVING_TICK)) cir.setReturnValue(false);
	}

	@Inject(method = "canEntityDespawn", at = @At("HEAD"), cancellable = true)
	private static void afterburner$despawn(Mob entity, ServerLevelAccessor level, CallbackInfoReturnable<Event.Result> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.DESPAWN)) cir.setReturnValue(Event.Result.DEFAULT);
	}

	@Inject(method = "getPotentialSpawns", at = @At("HEAD"), cancellable = true)
	private static void afterburner$potentialSpawns(LevelAccessor level, MobCategory category, BlockPos pos, WeightedRandomList<MobSpawnSettings.SpawnerData> oldList,
			CallbackInfoReturnable<WeightedRandomList<MobSpawnSettings.SpawnerData>> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.POTENTIAL_SPAWNS)) cir.setReturnValue(oldList);
	}

	@Inject(method = "checkSpawnPlacements", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPlacement(EntityType<?> entityType, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random,
			boolean defaultResult, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.SPAWN_PLACEMENT)) cir.setReturnValue(defaultResult);
	}

	@Inject(method = "checkSpawnPosition", at = @At("HEAD"), cancellable = true)
	private static void afterburner$spawnPosition(Mob mob, ServerLevelAccessor level, MobSpawnType spawnType, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.SPAWN_POSITION)) cir.setReturnValue(mob.checkSpawnRules(level, spawnType) && mob.checkSpawnObstruction(level));
	}

	@Inject(method = "getMaxSpawnPackSize", at = @At("HEAD"), cancellable = true)
	private static void afterburner$packSize(Mob entity, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.PACK_SIZE)) cir.setReturnValue(entity.getMaxSpawnClusterSize());
	}

	@Inject(method = "getMobGriefingEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$mobGriefing(Level level, @Nullable Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.MOB_GRIEFING)) cir.setReturnValue(level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING));
	}

	@Inject(method = "onVanillaGameEvent", at = @At("HEAD"), cancellable = true)
	private static void afterburner$gameEvent(Level level, Holder<GameEvent> vanillaEvent, Vec3 pos, GameEvent.Context context, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.GAME_EVENT)) cir.setReturnValue(false);
	}

	@Inject(method = "onEntityEnterSection", at = @At("HEAD"), cancellable = true)
	private static void afterburner$enterSection(Entity entity, long packedOldPos, long packedNewPos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.ENTER_SECTION)) ci.cancel();
	}

	@Inject(method = "canCreateFluidSource", at = @At("HEAD"), cancellable = true)
	private static void afterburner$fluidSource(Level level, BlockPos pos, BlockState state, boolean def, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.FLUID_SOURCE)) cir.setReturnValue(def);
	}

	@Inject(method = "onLivingHeal", at = @At("HEAD"), cancellable = true)
	private static void afterburner$heal(LivingEntity entity, float amount, CallbackInfoReturnable<Float> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.HEAL)) cir.setReturnValue(amount);
	}

	@Inject(method = "getItemBurnTime", at = @At("HEAD"), cancellable = true)
	private static void afterburner$burnTime(ItemStack itemStack, int burnTime, @Nullable RecipeType<?> recipeType, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.QUIET_EVENTS)) return;
		if (!Listened.has(Listened.BURN_TIME)) cir.setReturnValue(burnTime);
	}
}
