package com.afterburner.client.mixin.rb;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemClusterRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderer.class)
public abstract class RbItemCopiesMixin {
	@Unique
	private static final org.slf4j.Logger afterburner$LOGGER = org.slf4j.LoggerFactory.getLogger("afterburner");
	@Unique
	private static long afterburner$stacks, afterburner$copies, afterburner$next;

	@WrapMethod(method = "submitMultipleFromCount(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/ItemClusterRenderState;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/phys/AABB;)V")
	private static void afterburner$count(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, ItemClusterRenderState state,
			RandomSource random, AABB box, Operation<Void> original) {
		if (state.count != 0) {
			afterburner$stacks++;
			afterburner$copies += state.count;
			long now = System.nanoTime();
			if (now - afterburner$next >= 0) {
				if (afterburner$stacks > 0 && afterburner$next != 0) {
					afterburner$LOGGER.info("Afterburner item copies: {} stacks, {} model submits ({} per stack) in the last 10 s", afterburner$stacks,
							afterburner$copies, String.format("%.2f", afterburner$copies / (double) afterburner$stacks));
				}
				afterburner$stacks = 0;
				afterburner$copies = 0;
				afterburner$next = now + 10_000_000_000L;
			}
		}
		original.call(poseStack, collector, lightCoords, state, random, box);
	}
}
