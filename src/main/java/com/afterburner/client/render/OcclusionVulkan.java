package com.afterburner.client.render;

import com.afterburner.Afterburner;
import com.afterburner.client.mixin.render.VulkanDeviceAccessor;
import com.afterburner.client.mixin.render.VulkanEncoderAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;

import static org.lwjgl.util.shaderc.Shaderc.*;
import static org.lwjgl.util.vma.Vma.*;
import static org.lwjgl.vulkan.VK10.*;

final class OcclusionVulkan {
	private static final int RING = 3;

	private static final String PYRAMID_SOURCE = """
			#version 450
			layout(local_size_x = 8, local_size_y = 8) in;
			#ifdef FIRST
			layout(set = 0, binding = 2) uniform sampler2D Source;
			#else
			layout(set = 0, binding = 1, rg32f) readonly uniform image2D Source;
			#endif
			layout(set = 0, binding = 0, rg32f) writeonly uniform image2D Target;
			layout(push_constant) uniform Sizes {
			    ivec2 SourceSize;
			    ivec2 TargetSize;
			};

			vec2 read(ivec2 p) {
			    p = min(p, SourceSize - 1);
			#ifdef FIRST
			    return texelFetch(Source, p, 0).rr;
			#else
			    return imageLoad(Source, p).rg;
			#endif
			}

			void main() {
			    ivec2 p = ivec2(gl_GlobalInvocationID.xy);
			    if (p.x >= TargetSize.x || p.y >= TargetSize.y) return;
			    ivec2 s = p * 2;
			    vec2 a = read(s), b = read(s + ivec2(1, 0)), c = read(s + ivec2(0, 1)), d = read(s + ivec2(1, 1));
			    imageStore(Target, p, vec4(min(min(a.x, b.x), min(c.x, d.x)), max(max(a.y, b.y), max(c.y, d.y)), 0.0, 0.0));
			}
			""";

	private static final String TEST_SOURCE = """
			#version 450
			layout(local_size_x = 64) in;
			layout(set = 0, binding = 0) uniform sampler2D Pyramid;
			struct Box {
			    vec4 lo;
			    vec4 hi;
			};
			layout(std430, set = 0, binding = 1) readonly buffer Boxes { Box boxes[]; };
			layout(std430, set = 0, binding = 2) writeonly buffer Results { uint results[]; };
			layout(push_constant) uniform Info {
			    mat4 ViewProjection;
			    ivec2 ScreenSize;
			    int Levels;
			    uint Count;
			    uint Base;
			    int ZeroToOne;
			    int Margin;
			    int Whole;
			    float Slide;
			};
			const float GROW = 1.25;

			uint check(vec3 lo, vec3 hi, bool whole) {
			    vec2 low = vec2(1e30), high = vec2(-1e30);
			    float nearest = -1e30;
			    for (int i = 0; i < 8; i++) {
			        vec4 clip = ViewProjection * vec4((i & 1) != 0 ? hi.x : lo.x, (i & 2) != 0 ? hi.y : lo.y, (i & 4) != 0 ? hi.z : lo.z, 1.0);
			        if (clip.w < 1.0) return 0u;
			        vec3 ndc = clip.xyz / clip.w;
			        low = min(low, ndc.xy);
			        high = max(high, ndc.xy);
			        nearest = max(nearest, ZeroToOne != 0 ? ndc.z : ndc.z * 0.5 + 0.5);
			    }
			    vec2 size = vec2(ScreenSize);
			    ivec2 p0 = ivec2(floor((low * 0.5 + 0.5) * size)) - Margin;
			    ivec2 p1 = ivec2(floor((high * 0.5 + 0.5) * size)) + Margin;
			    if (whole && (any(lessThan(p0, ivec2(0))) || any(greaterThan(p1, ScreenSize - 1)))) return 0u;
			    p0 = max(p0, ivec2(0));
			    p1 = min(p1, ScreenSize - 1);
			    if (any(greaterThan(p0, p1))) return 0u;
			    int level = 0;
			    while (level < Levels - 1 && any(greaterThan((p1 >> (level + 1)) - (p0 >> (level + 1)), ivec2(1)))) level++;
			    ivec2 t0 = p0 >> (level + 1), t1 = p1 >> (level + 1);
			    vec2 a = texelFetch(Pyramid, t0, level).rg, b = texelFetch(Pyramid, ivec2(t1.x, t0.y), level).rg;
			    vec2 c = texelFetch(Pyramid, ivec2(t0.x, t1.y), level).rg, d = texelFetch(Pyramid, t1, level).rg;
			    float farthest = min(min(a.x, b.x), min(c.x, d.x));
			    float nearestDrawn = max(max(a.y, b.y), max(c.y, d.y));
			    if (farthest <= nearest) return 0u;
			    float slide = Slide * (nearestDrawn - nearest);
			    float allowed = slide > 1e-6 ? float(Margin) / slide : 1.0;
			    return uint(clamp(allowed, 1.0 / 256.0, 1.0) * 256.0);
			}

			void main() {
			    uint id = gl_GlobalInvocationID.x;
			    if (id >= Count) return;
			    Box b = boxes[Base + id];
			    #ifdef BOXES
			    uint answer = check(b.lo.xyz - 0.25, b.hi.xyz + 0.25, true);
			    #else
			    uint answer = check(b.lo.xyz - GROW, b.lo.xyz + (16.0 + GROW), Whole != 0);
			    #endif
			    results[Base + id] = answer;
			}
			""";

	private static VkDevice vk;
	private static long vma;
	private static long firstPipeline, downPipeline, testPipeline, boxPipeline;
	private static long pyramidSetLayout, testSetLayout, pyramidLayout, testLayout;
	private static long depthSampler, pyramidSampler;
	private static long pyramid, pyramidAllocation, pyramidView;
	private static long[] levelViews = new long[0];
	private static int pyramidWidth, pyramidHeight, pyramidLevels, sourceWidth, sourceHeight;
	private static boolean pyramidFresh;
	private static final Slot[] slots = new Slot[RING];
	private static boolean ready;

	private OcclusionVulkan() {
	}

	static final class Slot {
		long pool;
		long input, inputAllocation, inputAddress, inputCapacity;
		long results, resultsAllocation, resultsAddress, resultsCapacity;
		@Nullable GpuFence fence;
		long frame;
		SectionRenderDispatcher.RenderSection[] sections = new SectionRenderDispatcher.RenderSection[0];
		int count;
		Object[] owners = new Object[0];
		double[] positions = new double[0];
		int boxCount;
	}

	static boolean init() {
		try {
			if (!(((VulkanDeviceAccessor) RenderSystem.getDevice()).afterburner$backend() instanceof VulkanDevice device)) return false;
			vk = device.vkDevice();
			vma = device.vma();
			try (MemoryStack stack = MemoryStack.stackPush()) {
				VkPhysicalDeviceFeatures features = VkPhysicalDeviceFeatures.calloc(stack);
				vkGetPhysicalDeviceFeatures(vk.getPhysicalDevice(), features);
				VkFormatProperties format = VkFormatProperties.calloc(stack);
				vkGetPhysicalDeviceFormatProperties(vk.getPhysicalDevice(), VK_FORMAT_R32G32_SFLOAT, format);
				if ((format.optimalTilingFeatures() & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) == 0) {
					Afterburner.LOGGER.info("Occlusion culling: the graphics driver can't write float images from compute shaders");
					return false;
				}
				pyramidSetLayout = setLayout(stack, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER);
				testSetLayout = setLayout(stack, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER);
				pyramidLayout = pipelineLayout(stack, pyramidSetLayout, 16);
				testLayout = pipelineLayout(stack, testSetLayout, 100);
				firstPipeline = pipeline(stack, pyramidLayout, "#define FIRST\n", PYRAMID_SOURCE, "occlusion_pyramid_first");
				downPipeline = pipeline(stack, pyramidLayout, "", PYRAMID_SOURCE, "occlusion_pyramid");
				testPipeline = pipeline(stack, testLayout, "", TEST_SOURCE, "occlusion_test");
				boxPipeline = pipeline(stack, testLayout, "#define BOXES\n", TEST_SOURCE, "occlusion_boxes");
				depthSampler = sampler(stack, VK_SAMPLER_MIPMAP_MODE_NEAREST, 0);
				pyramidSampler = sampler(stack, VK_SAMPLER_MIPMAP_MODE_NEAREST, 16);
				for (int i = 0; i < RING; i++) {
					slots[i] = new Slot();
					VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(3, stack);
					sizes.get(0).type(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE).descriptorCount(64);
					sizes.get(1).type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(40);
					sizes.get(2).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(8);
					VkDescriptorPoolCreateInfo info = VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(40).pPoolSizes(sizes);
					LongBuffer pool = stack.mallocLong(1);
					check(vkCreateDescriptorPool(vk, info, null, pool), "descriptor pool");
					slots[i].pool = pool.get(0);
				}
			}
			ready = true;
			return true;
		} catch (RuntimeException | LinkageError e) {
			Afterburner.LOGGER.warn("Occlusion culling: compute shaders on Vulkan failed, {}", e.toString());
			return false;
		}
	}

	private static void check(int result, String what) {
		if (result != VK_SUCCESS) throw new IllegalStateException(what + " failed (" + result + ")");
	}

	private static long setLayout(MemoryStack stack, int... types) {
		VkDescriptorSetLayoutBinding.Buffer bindings = VkDescriptorSetLayoutBinding.calloc(types.length, stack);
		for (int i = 0; i < types.length; i++) {
			bindings.get(i).binding(i).descriptorType(types[i]).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
		}
		VkDescriptorSetLayoutCreateInfo info = VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings);
		LongBuffer layout = stack.mallocLong(1);
		check(vkCreateDescriptorSetLayout(vk, info, null, layout), "descriptor set layout");
		return layout.get(0);
	}

	private static long pipelineLayout(MemoryStack stack, long setLayout, int constants) {
		VkPushConstantRange.Buffer range = VkPushConstantRange.calloc(1, stack);
		range.get(0).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(constants);
		VkPipelineLayoutCreateInfo info = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(setLayout)).pPushConstantRanges(range);
		LongBuffer layout = stack.mallocLong(1);
		check(vkCreatePipelineLayout(vk, info, null, layout), "pipeline layout");
		return layout.get(0);
	}

	private static long pipeline(MemoryStack stack, long layout, String defines, String source, String name) {
		int line = source.indexOf('\n') + 1;
		String text = source.substring(0, line) + defines + source.substring(line);
		long compiler = shaderc_compiler_initialize(), options = shaderc_compile_options_initialize();
		if (compiler == 0 || options == 0) throw new IllegalStateException("no shader compiler");
		long module;
		try {
			shaderc_compile_options_set_target_env(options, shaderc_target_env_vulkan, shaderc_env_version_vulkan_1_0);
			long result = shaderc_compile_into_spv(compiler, text, shaderc_compute_shader, name, "main", options);
			try {
				if (result == 0 || shaderc_result_get_compilation_status(result) != shaderc_compilation_status_success) {
					throw new IllegalStateException(name + " didn't compile: " + (result == 0 ? "" : shaderc_result_get_error_message(result)));
				}
				ByteBuffer spirv = shaderc_result_get_bytes(result);
				VkShaderModuleCreateInfo info = VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spirv);
				LongBuffer handle = stack.mallocLong(1);
				check(vkCreateShaderModule(vk, info, null, handle), "shader module");
				module = handle.get(0);
			} finally {
				if (result != 0) shaderc_result_release(result);
			}
		} finally {
			shaderc_compile_options_release(options);
			shaderc_compiler_release(compiler);
		}
		try {
			VkComputePipelineCreateInfo.Buffer info = VkComputePipelineCreateInfo.calloc(1, stack);
			info.get(0).sType$Default().layout(layout).stage(VkPipelineShaderStageCreateInfo.calloc(stack).sType$Default()
					.stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main")));
			LongBuffer pipeline = stack.mallocLong(1);
			check(vkCreateComputePipelines(vk, VK_NULL_HANDLE, info, null, pipeline), "compute pipeline");
			return pipeline.get(0);
		} finally {
			vkDestroyShaderModule(vk, module, null);
		}
	}

	private static long sampler(MemoryStack stack, int mipmapMode, float maxLod) {
		VkSamplerCreateInfo info = VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_NEAREST).minFilter(VK_FILTER_NEAREST)
				.mipmapMode(mipmapMode).addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
				.addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).minLod(0).maxLod(maxLod);
		LongBuffer sampler = stack.mallocLong(1);
		check(vkCreateSampler(vk, info, null, sampler), "sampler");
		return sampler.get(0);
	}

	static boolean working() {
		return ready;
	}

	static boolean test(RenderPass pass, SectionRenderDispatcher.RenderSection[] sections, int count, ByteBuffer tests, int boxes, ByteBuffer boxBytes,
			Matrix4f viewProjection, boolean zeroToOne) {
		if (!ready) return false;
		if (!(pass instanceof RestartablePass restartable) || restartable.afterburner$descriptor() == null) return OcclusionCulling.skip("the render pass can't be restarted");
		RenderPassDescriptor descriptor = restartable.afterburner$descriptor();
		RenderPassDescriptor.Attachment<?> depthAttachment = descriptor.depthAttachment();
		if (depthAttachment == null) return OcclusionCulling.skip("the terrain isn't drawn with a depth texture");
		GpuTextureView depth = depthAttachment.textureView();
		GpuTexture depthTexture = depth.texture();
		if (!(depth instanceof VulkanGpuTextureView depthView)) return OcclusionCulling.skip("the depth texture isn't a Vulkan one");
		if ((depthTexture.usage() & GpuTexture.USAGE_TEXTURE_BINDING) == 0 || depthTexture.getFormat() != GpuFormat.D32_FLOAT && depthTexture.getFormat() != GpuFormat.D16_UNORM) {
			return OcclusionCulling.skip("the depth texture can't be read by shaders (" + depthTexture.getFormat() + ")");
		}
		int width = depth.getWidth(0), height = depth.getHeight(0);
		if (width < 1 || height < 1) return false;
		RenderPass.RenderArea area = descriptor.renderArea();
		if (area.x() != 0 || area.y() != 0 || area.width() != width || area.height() != height) return OcclusionCulling.skip("the render pass doesn't cover the depth texture");
		Slot slot = null;
		for (Slot s : slots) {
			if (s.fence == null) {
				slot = s;
				break;
			}
		}
		if (slot == null) return false;
		Slot free = slot;
		int total = count + boxes;
		boolean[] ran = {false};
		RuntimeException[] failure = {null};
		boolean restarted = restartable.afterburner$restart(() -> {
			try {
				CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
				if (!(encoder instanceof FrontendCommandEncoder frontend) || !(frontend.backend() instanceof VulkanCommandEncoder vulkan)) return;
				VkCommandBuffer cmd = ((VulkanEncoderAccessor) vulkan).afterburner$commandBuffer();
				prepare(width, height, free, total);
				MemoryUtil.memCopy(MemoryUtil.memAddress(tests), free.inputAddress, (long) count * 32);
				if (boxes > 0) MemoryUtil.memCopy(MemoryUtil.memAddress(boxBytes), free.inputAddress + (long) count * 32, (long) boxes * 32);
				vmaFlushAllocation(vma, free.inputAllocation, 0, (long) total * 32);
				record(cmd, free, depthView.vkImageView(), width, height, count, boxes, viewProjection, zeroToOne);
				free.fence = encoder.createFence();
				ran[0] = true;
			} catch (RuntimeException e) {
				failure[0] = e;
			}
		});
		if (failure[0] != null) {
			ready = false;
			Afterburner.LOGGER.warn("Occlusion culling: the Vulkan compute test failed, {}; it's off for this session", failure[0].toString());
			return false;
		}
		if (!restarted) return OcclusionCulling.skip("the render pass can't be restarted here");
		if (!ran[0]) return false;
		free.frame = OcclusionCulling.frame();
		if (free.sections.length < count) free.sections = new SectionRenderDispatcher.RenderSection[Math.max(count, free.sections.length * 2)];
		System.arraycopy(sections, 0, free.sections, 0, count);
		free.count = count;
		if (free.owners.length < boxes) {
			free.owners = new Object[Math.max(boxes, free.owners.length * 2)];
			free.positions = new double[free.owners.length * 3];
		}
		System.arraycopy(EntityCulling.owners(), 0, free.owners, 0, boxes);
		System.arraycopy(EntityCulling.positions(), 0, free.positions, 0, boxes * 3);
		free.boxCount = boxes;
		return true;
	}

	private static void prepare(int width, int height, Slot slot, int total) {
		if (width != sourceWidth || height != sourceHeight) {
			if (pyramid != 0) {
				vkDeviceWaitIdle(vk);
				for (long view : levelViews) vkDestroyImageView(vk, view, null);
				vkDestroyImageView(vk, pyramidView, null);
				vmaDestroyImage(vma, pyramid, pyramidAllocation);
				pyramid = 0;
			}
			sourceWidth = width;
			sourceHeight = height;
			pyramidWidth = (width + 1) / 2;
			pyramidHeight = (height + 1) / 2;
			pyramidLevels = 32 - Integer.numberOfLeadingZeros(Math.max(pyramidWidth, pyramidHeight));
			try (MemoryStack stack = MemoryStack.stackPush()) {
				VkImageCreateInfo info = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(VK_FORMAT_R32G32_SFLOAT)
						.mipLevels(pyramidLevels).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT).tiling(VK_IMAGE_TILING_OPTIMAL)
						.usage(VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT).sharingMode(VK_SHARING_MODE_EXCLUSIVE)
						.initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
				info.extent().set(OcclusionPortable.mipBase(pyramidWidth, pyramidLevels), OcclusionPortable.mipBase(pyramidHeight, pyramidLevels), 1);
				VmaAllocationCreateInfo alloc = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO);
				LongBuffer image = stack.mallocLong(1);
				PointerBuffer allocation = stack.mallocPointer(1);
				check(vmaCreateImage(vma, info, alloc, image, allocation, null), "pyramid image");
				pyramid = image.get(0);
				pyramidAllocation = allocation.get(0);
				pyramidView = view(stack, 0, pyramidLevels);
				levelViews = new long[pyramidLevels];
				for (int i = 0; i < pyramidLevels; i++) levelViews[i] = view(stack, i, 1);
			}
			pyramidFresh = true;
		}
		long inputBytes = Math.max((long) total * 32, 32), resultBytes = Math.max((long) total * 4, 4);
		if (slot.inputCapacity < inputBytes) {
			if (slot.input != 0) vmaDestroyBuffer(vma, slot.input, slot.inputAllocation);
			slot.inputCapacity = Math.max(inputBytes * 3 / 2, 64 * 1024);
			long[] made = buffer(slot.inputCapacity, VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT);
			slot.input = made[0];
			slot.inputAllocation = made[1];
			slot.inputAddress = made[2];
		}
		if (slot.resultsCapacity < resultBytes) {
			if (slot.results != 0) vmaDestroyBuffer(vma, slot.results, slot.resultsAllocation);
			slot.resultsCapacity = Math.max(resultBytes * 3 / 2, 16 * 1024);
			long[] made = buffer(slot.resultsCapacity, VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT);
			slot.results = made[0];
			slot.resultsAllocation = made[1];
			slot.resultsAddress = made[2];
		}
	}

	private static long view(MemoryStack stack, int level, int levels) {
		VkImageViewCreateInfo info = VkImageViewCreateInfo.calloc(stack).sType$Default().image(pyramid).viewType(VK_IMAGE_VIEW_TYPE_2D).format(VK_FORMAT_R32G32_SFLOAT);
		info.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).baseMipLevel(level).levelCount(levels).baseArrayLayer(0).layerCount(1);
		LongBuffer view = stack.mallocLong(1);
		check(vkCreateImageView(vk, info, null, view), "pyramid view");
		return view.get(0);
	}

	private static long[] buffer(long size, int access) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			VkBufferCreateInfo info = VkBufferCreateInfo.calloc(stack).sType$Default().size(size).usage(VK_BUFFER_USAGE_STORAGE_BUFFER_BIT)
					.sharingMode(VK_SHARING_MODE_EXCLUSIVE);
			VmaAllocationCreateInfo alloc = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO).flags(access | VMA_ALLOCATION_CREATE_MAPPED_BIT);
			LongBuffer buffer = stack.mallocLong(1);
			PointerBuffer allocation = stack.mallocPointer(1);
			VmaAllocationInfo result = VmaAllocationInfo.calloc(stack);
			check(vmaCreateBuffer(vma, info, alloc, buffer, allocation, result), "buffer");
			if (result.pMappedData() == 0) throw new IllegalStateException("buffer isn't mapped");
			return new long[]{buffer.get(0), allocation.get(0), result.pMappedData()};
		}
	}

	private static void record(VkCommandBuffer cmd, Slot slot, long depthView, int width, int height, int count, int boxes, Matrix4f viewProjection, boolean zeroToOne) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			check(vkResetDescriptorPool(vk, slot.pool, 0), "descriptor pool reset");
			if (pyramidFresh) {
				VkImageMemoryBarrier.Buffer image = VkImageMemoryBarrier.calloc(1, stack);
				image.get(0).sType$Default().srcAccessMask(0).dstAccessMask(VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT)
						.oldLayout(VK_IMAGE_LAYOUT_UNDEFINED).newLayout(VK_IMAGE_LAYOUT_GENERAL).srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
						.dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).image(pyramid);
				image.get(0).subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).baseMipLevel(0).levelCount(pyramidLevels).baseArrayLayer(0).layerCount(1);
				vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, null, null, image);
				pyramidFresh = false;
			}
			barrier(cmd, stack, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_ACCESS_MEMORY_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
					VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);

			ByteBuffer sizes = stack.malloc(16);
			vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, firstPipeline);
			long set = pyramidSet(stack, slot, levelViews[0], 0, depthView);
			vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pyramidLayout, 0, stack.longs(set), null);
			sizes.putInt(0, width).putInt(4, height).putInt(8, pyramidWidth).putInt(12, pyramidHeight);
			vkCmdPushConstants(cmd, pyramidLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, sizes);
			vkCmdDispatch(cmd, (pyramidWidth + 7) / 8, (pyramidHeight + 7) / 8, 1);

			vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, downPipeline);
			int w = pyramidWidth, h = pyramidHeight;
			for (int level = 1; level < pyramidLevels; level++) {
				int sw = w, sh = h;
				w = (w + 1) / 2;
				h = (h + 1) / 2;
				barrier(cmd, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
				set = pyramidSet(stack, slot, levelViews[level], levelViews[level - 1], 0);
				vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pyramidLayout, 0, stack.longs(set), null);
				sizes.putInt(0, sw).putInt(4, sh).putInt(8, w).putInt(12, h);
				vkCmdPushConstants(cmd, pyramidLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, sizes);
				vkCmdDispatch(cmd, (w + 7) / 8, (h + 7) / 8, 1);
			}
			barrier(cmd, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);

			ByteBuffer info = stack.malloc(100);
			viewProjection.get(0, info);
			info.putInt(64, width).putInt(68, height).putInt(72, pyramidLevels).putInt(76, count).putInt(80, 0).putInt(84, zeroToOne ? 1 : 0)
					.putInt(88, Math.max(2, (height + 179) / 180)).putInt(92, 1).putFloat(96, OcclusionCulling.slide(width, height));
			set = testSet(stack, slot, 0, (long) count * 32, 0, (long) count * 4);
			vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, testPipeline);
			vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, testLayout, 0, stack.longs(set), null);
			vkCmdPushConstants(cmd, testLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, info);
			vkCmdDispatch(cmd, (count + 63) / 64, 1, 1);
			if (boxes > 0) {
				set = testSet(stack, slot, 0, (long) (count + boxes) * 32, 0, (long) (count + boxes) * 4);
				info.putInt(76, boxes).putInt(80, count);
				vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, boxPipeline);
				vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, testLayout, 0, stack.longs(set), null);
				vkCmdPushConstants(cmd, testLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, info);
				vkCmdDispatch(cmd, (boxes + 63) / 64, 1, 1);
			}
			barrier(cmd, stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_HOST_BIT, VK_ACCESS_HOST_READ_BIT);
			VulkanCommandEncoder.memoryBarrier(cmd, stack);
		}
	}

	private static void barrier(VkCommandBuffer cmd, MemoryStack stack, int srcStage, int srcAccess, int dstStage, int dstAccess) {
		VkMemoryBarrier.Buffer memory = VkMemoryBarrier.calloc(1, stack);
		memory.get(0).sType$Default().srcAccessMask(srcAccess).dstAccessMask(dstAccess);
		vkCmdPipelineBarrier(cmd, srcStage, dstStage, 0, memory, null, null);
	}

	private static long allocate(MemoryStack stack, Slot slot, long layout) {
		VkDescriptorSetAllocateInfo info = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(slot.pool).pSetLayouts(stack.longs(layout));
		LongBuffer set = stack.mallocLong(1);
		check(vkAllocateDescriptorSets(vk, info, set), "descriptor set");
		return set.get(0);
	}

	private static long pyramidSet(MemoryStack stack, Slot slot, long target, long sourceLevel, long depthView) {
		long set = allocate(stack, slot, pyramidSetLayout);
		VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(2, stack);
		writes.get(0).sType$Default().dstSet(set).dstBinding(0).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE)
				.pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(target).imageLayout(VK_IMAGE_LAYOUT_GENERAL));
		if (depthView != 0) {
			writes.get(1).sType$Default().dstSet(set).dstBinding(2).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
					.pImageInfo(VkDescriptorImageInfo.calloc(1, stack).sampler(depthSampler).imageView(depthView).imageLayout(VK_IMAGE_LAYOUT_GENERAL));
		} else {
			writes.get(1).sType$Default().dstSet(set).dstBinding(1).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_IMAGE)
					.pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(sourceLevel).imageLayout(VK_IMAGE_LAYOUT_GENERAL));
		}
		vkUpdateDescriptorSets(vk, writes, null);
		return set;
	}

	private static long testSet(MemoryStack stack, Slot slot, long inputOffset, long inputBytes, long resultOffset, long resultBytes) {
		long set = allocate(stack, slot, testSetLayout);
		VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(3, stack);
		writes.get(0).sType$Default().dstSet(set).dstBinding(0).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
				.pImageInfo(VkDescriptorImageInfo.calloc(1, stack).sampler(pyramidSampler).imageView(pyramidView).imageLayout(VK_IMAGE_LAYOUT_GENERAL));
		writes.get(1).sType$Default().dstSet(set).dstBinding(1).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
				.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(slot.input).offset(inputOffset).range(inputBytes));
		writes.get(2).sType$Default().dstSet(set).dstBinding(2).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
				.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(slot.results).offset(resultOffset).range(resultBytes));
		vkUpdateDescriptorSets(vk, writes, null);
		return set;
	}

	static @Nullable Slot oldestDone() {
		Slot oldest = null;
		for (Slot s : slots) {
			if (s != null && s.fence != null && (oldest == null || s.frame < oldest.frame)) oldest = s;
		}
		if (oldest == null || !oldest.fence.awaitCompletion(0)) return null;
		vmaInvalidateAllocation(vma, oldest.resultsAllocation, 0, (long) (oldest.count + oldest.boxCount) * 4);
		return oldest;
	}

	static double allowed(Slot slot, int i) {
		return OcclusionCulling.allowedBlocks(MemoryUtil.memGetInt(slot.resultsAddress + (long) i * 4), OcclusionCulling.STEPS);
	}

	static void close() {
		if (vk == null) return;
		ready = false;
		vkDeviceWaitIdle(vk);
		for (Slot slot : slots) {
			if (slot == null) continue;
			release(slot);
			if (slot.input != 0) vmaDestroyBuffer(vma, slot.input, slot.inputAllocation);
			if (slot.results != 0) vmaDestroyBuffer(vma, slot.results, slot.resultsAllocation);
			slot.input = slot.results = 0;
			if (slot.pool != 0) vkDestroyDescriptorPool(vk, slot.pool, null);
			slot.pool = 0;
		}
		if (pyramid != 0) {
			for (long view : levelViews) vkDestroyImageView(vk, view, null);
			vkDestroyImageView(vk, pyramidView, null);
			vmaDestroyImage(vma, pyramid, pyramidAllocation);
			pyramid = 0;
			levelViews = new long[0];
		}
		for (long pipeline : new long[] {firstPipeline, downPipeline, testPipeline, boxPipeline}) {
			if (pipeline != 0) vkDestroyPipeline(vk, pipeline, null);
		}
		for (long layout : new long[] {pyramidLayout, testLayout}) {
			if (layout != 0) vkDestroyPipelineLayout(vk, layout, null);
		}
		for (long layout : new long[] {pyramidSetLayout, testSetLayout}) {
			if (layout != 0) vkDestroyDescriptorSetLayout(vk, layout, null);
		}
		for (long sampler : new long[] {depthSampler, pyramidSampler}) {
			if (sampler != 0) vkDestroySampler(vk, sampler, null);
		}
		firstPipeline = downPipeline = testPipeline = boxPipeline = pyramidLayout = testLayout = 0;
		pyramidSetLayout = testSetLayout = depthSampler = pyramidSampler = 0;
		sourceWidth = sourceHeight = 0;
		vk = null;
	}

	static void release(Slot slot) {
		if (slot.fence != null) slot.fence.close();
		slot.fence = null;
		java.util.Arrays.fill(slot.sections, 0, slot.count, null);
		java.util.Arrays.fill(slot.owners, 0, slot.boxCount, null);
		slot.boxCount = 0;
	}
}
