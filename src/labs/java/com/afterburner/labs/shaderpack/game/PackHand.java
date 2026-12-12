package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.mixin.shader.GameRendererAccessor;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class PackHand implements AutoCloseable {
	private static @Nullable Boolean only;
	private static final Matrix4f VIEW = new Matrix4f();

	private final RenderBuffers buffers;
	private final FeatureRenderDispatcher dispatcher;
	private final SubmitNodeStorage submits = new SubmitNodeStorage();
	private final Projection projection = new Projection();
	private final ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("afterburner hand");

	PackHand(Minecraft mc) {
		this.buffers = new RenderBuffers(0);
		this.buffers.sectionBufferPool().close();
		this.buffers.fixedBufferPack().close();
		this.dispatcher = new FeatureRenderDispatcher(this.buffers, mc.getModelManager(), mc.getAtlasManager(), mc.font, mc.gameRenderer.gameRenderState());
	}

	public static void view(Matrix4fc view) {
		VIEW.set(view);
	}

	public static boolean skips(ItemStack stack) {
		Boolean o = only;
		return o != null && translucent(stack) != o;
	}

	private static boolean translucent(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item
			&& Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(item.getBlock().defaultBlockState()).hasMaterialFlag(BakedQuad.FLAG_TRANSLUCENT);
	}

	public static void submitLate(FirstPersonHandsAndItemsRenderState hands, Runnable submit) {
		if (!translucent(hands.mainHandItem) && !translucent(hands.offHandItem)) return;
		only = Boolean.TRUE;
		try {
			submit.run();
		} finally {
			only = null;
		}
	}

	boolean drawSolid(Minecraft mc) {
		GameRenderer game = mc.gameRenderer;
		GameRenderState state = game.gameRenderState();
		CameraRenderState camera = state.levelRenderState.cameraRenderState;
		PlayerRenderState player = state.levelRenderState.playerRenderState;
		if (camera.isPanoramicMode || !player.hasPlayer || !state.optionsRenderState.cameraType.isFirstPerson() || camera.entityRenderState.isSleeping
				|| state.guiRenderState.isHudHidden || mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR
				|| player.firstPersonHandsAndItems == null) {
			return false;
		}
		GameRendererAccessor access = (GameRendererAccessor) game;
		this.projection.setupPerspective(0.05F, camera.depthFar, camera.hudFov, state.windowRenderState.width, state.windowRenderState.height);
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(this.projectionBuffer.getBuffer(this.projection), ProjectionType.PERSPECTIVE);
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix().identity().mul(VIEW);
		PackIds.hand(true);
		try {
			PoseStack pose = new PoseStack();
			pose.mulPose(VIEW.invert(new Matrix4f()));
			access.afterburner$bobHurt(camera, pose);
			if (state.optionsRenderState.bobView) access.afterburner$bobView(camera, pose);
			only = Boolean.FALSE;
			try {
				game.firstPersonHandsAndItemsRenderer.submitHandsWithItems(camera.cameraEntityPartialTicks, pose, this.submits, player,
					player.firstPersonHandsAndItems);
			} finally {
				only = null;
			}
			var target = game.mainRenderTarget();
			try (FeatureRenderDispatcher.PreparedFrame frame = this.dispatcher.prepareFrame(this.submits);
					RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Item in hand", target.getColorTextureView(),
						Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				RenderSystem.bindDefaultUniforms(pass);
				FeatureRenderDispatcher.renderAllFeatures(pass, frame);
			}
			this.buffers.stagedVertexBuffer().endFrame();
		} finally {
			PackIds.hand(false);
			modelView.popMatrix();
			RenderSystem.restoreProjectionMatrix();
		}
		return true;
	}

	@Override
	public void close() {
		this.dispatcher.close();
		this.buffers.stagedVertexBuffer().close();
		this.projectionBuffer.close();
	}
}
