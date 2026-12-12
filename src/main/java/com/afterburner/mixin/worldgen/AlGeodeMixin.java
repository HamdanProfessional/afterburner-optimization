package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.ScratchLinkedList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedList;

@Mixin(GeodeFeature.class)
public abstract class AlGeodeMixin {
	@WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Lists;newLinkedList()Ljava/util/LinkedList;"))
	private LinkedList<?> afterburner$scratchList(Operation<LinkedList<?>> original) {
		return new ScratchLinkedList<>();
	}
}
