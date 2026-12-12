package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.LevelAccessor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldGenRegion.class)
public abstract class WgLazyAttributesMixin {
	@Unique
	private volatile @Nullable EnvironmentAttributeSystem afterburner$attributes;

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;addStaticLayers(Lnet/minecraft/world/level/LevelAccessor;)Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;"))
	private EnvironmentAttributeSystem.Builder afterburner$notYet(EnvironmentAttributeSystem.Builder builder, LevelAccessor level,
			Operation<EnvironmentAttributeSystem.Builder> original) {
		return MixinFailures.failed(Features.LAZY_REGION_ATTRIBUTES) ? original.call(builder, level) : builder;
	}

	@ModifyReturnValue(method = "environmentAttributes", at = @At("RETURN"))
	private EnvironmentAttributeReader afterburner$builtWhenRead(EnvironmentAttributeReader empty) {
		if (MixinFailures.failed(Features.LAZY_REGION_ATTRIBUTES)) return empty;
		EnvironmentAttributeSystem attributes = this.afterburner$attributes;
		if (attributes == null) {
			attributes = EnvironmentAttributeSystem.builder().addStaticLayers((WorldGenRegion) (Object) this).build();
			this.afterburner$attributes = attributes;
		}
		return attributes;
	}
}
