package com.afterburner.mixin.entity;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.entity.EpChecks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

import java.util.function.Predicate;

@Mixin(EntitySelector.class)
public abstract class EpPushMixin {
	@WrapMethod(method = "pushableBy")
	private static Predicate<Entity> afterburner$pushableBy(Entity entity, Operation<Predicate<Entity>> original) {
		Predicate<Entity> vanilla = original.call(entity);
		if (MixinFailures.failed(Features.ENTITY_CHECKS)) return vanilla;
		Level level = entity.level();
		if (level.isClientSide() || !level.getScoreboard().getPlayerTeams().isEmpty()) return vanilla;
		return new EpChecks.Pushable(vanilla, level.getScoreboard().getPlayerTeams());
	}
}
