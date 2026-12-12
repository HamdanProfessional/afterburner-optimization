package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.mixin.shader.GameRendererAccessor;
import com.afterburner.labs.mixin.shader.ItemInHandRendererAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class PackHand {
	private static @Nullable Boolean only;
	private static MultiBufferSource.@Nullable BufferSource buffers;

	private PackHand() {
	}

	public static boolean skips(ItemStack stack) {
		Boolean o = only;
		return o != null && translucent(stack) != o;
	}

	private static boolean translucent(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item
			&& ItemBlockRenderTypes.getChunkRenderType(item.getBlock().defaultBlockState()) == RenderType.translucent();
	}

	public static void drawLate(ItemInHandRenderer hands, Runnable draw) {
		ItemInHandRendererAccessor items = (ItemInHandRendererAccessor) hands;
		if (!translucent(items.afterburner$mainHandItem()) && !translucent(items.afterburner$offHandItem())) return;
		only = Boolean.TRUE;
		try {
			draw.run();
		} finally {
			only = null;
		}
	}

	static boolean drawSolid(Minecraft mc, Matrix4fc view, float partialTick) {
		GameRenderer game = mc.gameRenderer;
		GameRendererAccessor access = (GameRendererAccessor) game;
		LocalPlayer player = mc.player;
		if (!access.afterburner$renderHand() || game.isPanoramicMode() || player == null || mc.gameMode == null) return false;
		boolean sleeping = mc.getCameraEntity() instanceof LivingEntity living && living.isSleeping();
		if (!mc.options.getCameraType().isFirstPerson() || sleeping || mc.options.hideGui || mc.gameMode.getPlayerMode() == GameType.SPECTATOR) {
			return false;
		}
		MultiBufferSource.BufferSource source = buffers;
		if (source == null) buffers = source = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));
		Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
		VertexSorting sorting = RenderSystem.getVertexSorting();
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		only = Boolean.FALSE;
		try {
			game.resetProjectionMatrix(game.getProjectionMatrix(access.afterburner$fov(game.getMainCamera(), partialTick, false)));
			PoseStack pose = new PoseStack();
			pose.mulPose(view.invert(new Matrix4f()));
			modelView.set(view);
			RenderSystem.applyModelViewMatrix();
			access.afterburner$bobHurt(pose, partialTick);
			if (mc.options.bobView().get()) access.afterburner$bobView(pose, partialTick);
			game.lightTexture().turnOnLightLayer();
			game.itemInHandRenderer.renderHandsWithItems(partialTick, pose, source, player,
				mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick));
			game.lightTexture().turnOffLightLayer();
		} finally {
			only = null;
			modelView.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.setProjectionMatrix(projection, sorting);
		}
		return true;
	}
}
