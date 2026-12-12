package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperContainers;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

@Mixin(HopperBlockEntity.class)
public abstract class HopperContainersMixin implements HopperContainers.Remembered {
	@Shadow
	private Direction facing;
	@Unique
	private HopperContainers.@Nullable Found afterburner$below;
	@Unique
	private HopperContainers.@Nullable Found afterburner$above;

	@Override
	public HopperContainers.@Nullable Found afterburner$found(boolean above) {
		return above ? afterburner$above : afterburner$below;
	}

	@Override
	public void afterburner$remember(boolean above, HopperContainers.@Nullable Found found) {
		if (above) afterburner$above = found;
		else afterburner$below = found;
	}

	@WrapMethod(method = "getAttachedContainer")
	private static @Nullable Container afterburner$rememberAttached(Level level, BlockPos blockPos, HopperBlockEntity self,
			Operation<Container> original) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return original.call(level, blockPos, self);
		HopperContainers.Remembered hopper = (HopperContainers.Remembered) self;
		BlockPos pos = blockPos.relative(((HopperContainersMixin) (Object) self).facing);
		Container container = HopperContainers.recall(level, hopper, false, pos, null);
		if (container != null) return container;
		container = original.call(level, blockPos, self);
		HopperContainers.remember(level, hopper, false, pos, container);
		return container;
	}

	@WrapMethod(method = "getSourceContainer")
	private static @Nullable Container afterburner$rememberSource(Level level, Hopper hopper, BlockPos pos, BlockState state,
			Operation<Container> original) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return original.call(level, hopper, pos, state);
		if (!(hopper instanceof HopperContainers.Remembered remembered)) return original.call(level, hopper, pos, state);
		Container container = HopperContainers.recall(level, remembered, true, pos, state);
		if (container != null) return container;
		container = original.call(level, hopper, pos, state);
		HopperContainers.remember(level, remembered, true, pos, container);
		return container;
	}

	@WrapOperation(method = "getItemsAtAndAbove", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
	private static List<ItemEntity> afterburner$onlyWhereItemsAre(Level level, Class<ItemEntity> type, AABB box, Predicate<? super ItemEntity> selector,
			Operation<List<ItemEntity>> original) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return original.call(level, type, box, selector);
		if (type == ItemEntity.class && !HopperContainers.mayHaveItems(level, box)) return new ArrayList<>();
		return original.call(level, type, box, selector);
	}
}
