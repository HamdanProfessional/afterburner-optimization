package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.CenterDepthMath;
import com.afterburner.labs.shaderpack.UpscaleShaders;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class CenterDepth implements AutoCloseable {
	static final boolean ENABLED = "true".equalsIgnoreCase(System.getProperty("afterburner.labs.centerDepth"));
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");

	private static final Identifier VERTEX = Identifier.fromNamespaceAndPath("afterburner", "centerdepth/fullscreen.vsh");
	private static final Identifier FRAGMENT = Identifier.fromNamespaceAndPath("afterburner", "centerdepth/sample.fsh");
	private static final String SAMPLE = CenterDepthMath.SAMPLE;
	private static final Map<Identifier, String> SOURCES = Map.of(VERTEX, UpscaleShaders.VERTEX, FRAGMENT, SAMPLE);
	private static final ShaderSource SHADERS = new ShaderSource() {
		@Override
		public @Nullable String getShader(Identifier id, ShaderType type) {
			return SOURCES.get(id);
		}

		@Override
		public ShaderSource.@Nullable CachedIncludeSource getInclude(Identifier id) {
			return null;
		}

		@Override
		public void close() {
		}
	};

	private @Nullable CompiledRenderPipeline pipeline;
	private @Nullable GpuTexture texture;
	private @Nullable GpuTextureView view;
	private @Nullable GpuBuffer buffer;
	private final GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
	private boolean pending;
	private boolean failed;
	private volatile float latest = Float.NaN;

	float latest() {
		return this.latest;
	}

	void sample(GpuTextureView depth) {
		if (this.failed || this.pending) return;
		try {
			GpuDevice device = RenderSystem.getDevice();
			if (this.pipeline == null) {
				BindGroupLayout layout = BindGroupLayout.builder().withUniform(UpscaleShaders.SAMPLER, UniformType.COMBINED_IMAGE_SAMPLER).build();
				RenderPipeline p = RenderPipeline.builder()
					.withLocation(Identifier.fromNamespaceAndPath("afterburner", "centerdepth/sample"))
					.withVertexShader(VERTEX)
					.withFragmentShader(FRAGMENT)
					.withBindGroupLayout(layout)
					.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
					.withCull(false)
					.withColorTargetState(0, new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
					.build();
				this.pipeline = device.compilePipeline(p, SHADERS, Util.backgroundExecutor()).join().finishCompile();
				this.texture = device.createTexture("Afterburner centre depth", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC,
					GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
				this.view = device.createTextureView(this.texture);
				this.buffer = device.createBuffer(() -> "Afterburner centre depth readback", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, 4L);
			}
			CommandEncoder encoder = device.createCommandEncoder();
			try (RenderPass pass = encoder.createRenderPass(() -> "Afterburner centre depth", this.view, Optional.empty())) {
				pass.setPipeline(this.pipeline);
				pass.setUniform(UpscaleShaders.SAMPLER, depth, this.nearest);
				pass.draw(3, 1, 0, 0);
			}
			GpuBuffer target = this.buffer;
			this.pending = true;
			encoder.copyTextureToBuffer(this.texture, target, 0L, () -> {
				try (GpuBufferSlice.MappedView read = target.map(true, false)) {
					this.latest = Float.intBitsToFloat(read.data().order(ByteOrder.LITTLE_ENDIAN).getInt(0));
				} catch (RuntimeException e) {
					this.fail(e);
				}
				this.pending = false;
			}, 0);
		} catch (RuntimeException e) {
			this.fail(e);
		}
	}

	private void fail(RuntimeException e) {
		if (!this.failed) LOGGER.warn("[Afterburner] The centre depth read failed; centerDepthSmooth stays 0", e);
		this.failed = true;
	}

	@Override
	public void close() {
		if (this.view != null) this.view.close();
		if (this.texture != null) this.texture.close();
		if (this.buffer != null) this.buffer.close();
		if (this.pipeline != null) this.pipeline.close();
		this.view = null;
		this.texture = null;
		this.buffer = null;
		this.pipeline = null;
	}
}
