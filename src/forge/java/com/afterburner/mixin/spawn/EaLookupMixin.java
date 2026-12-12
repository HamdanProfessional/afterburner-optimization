package com.afterburner.mixin.spawn;

import com.afterburner.spawn.SpawnCensus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityLookup.class)
public abstract class EaLookupMixin {
	@Inject(method = "add", at = @At("TAIL"))
	private void afterburner$added(EntityAccess access, CallbackInfo ci) {
		if (!(access instanceof Entity entity) || !(entity.level() instanceof SpawnCensus.Holder holder)) return;
		if (entity.getType().getCategory() == MobCategory.MISC) return;
		if (((EntityLookup<?>) (Object) this).getEntity(entity.getId()) == entity) holder.afterburner$census().putIfAbsent(entity.getId(), entity);
	}

	@Inject(method = "remove", at = @At("TAIL"))
	private void afterburner$removed(EntityAccess access, CallbackInfo ci) {
		if (!(access instanceof Entity entity) || !(entity.level() instanceof SpawnCensus.Holder holder)) return;
		if (((EntityLookup<?>) (Object) this).getEntity(entity.getId()) == null) holder.afterburner$census().remove(entity.getId());
	}
}
