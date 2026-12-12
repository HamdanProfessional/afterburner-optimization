package com.afterburner.loader.legacy.runtime;

import java.util.LinkedHashMap;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.dimension.DimensionType;

public final class LegacyRender2 {
    private static final LegacyMultiBufferSource.BufferSource EMPTY_SOURCE =
            new LegacyMultiBufferSource.BufferSource(null, new LinkedHashMap<>());
    private static final LegacyOutlineBufferSource EMPTY_OUTLINE = new LegacyOutlineBufferSource(EMPTY_SOURCE);
    private static final LightCoordsUtil LIGHT = new LightCoordsUtil();
    private static final Vector3f[] LIGHT_DIRECTIONS = { new Vector3f(0.2F, 1.0F, -0.7F), new Vector3f(-0.2F, 1.0F, 0.7F) };
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final float[] WHITE = { 1.0F, 1.0F, 1.0F, 1.0F };
    private static final LegacyRenderType.CompositeState COMPOSITE_STATE =
            LegacyRenderType.CompositeState.builder().createCompositeState(false);

    private LegacyRender2() {
    }

    public static LegacyMultiBufferSource.BufferSource bufferSource(final RenderBuffers buffers) {
        return EMPTY_SOURCE;
    }

    public static LegacyMultiBufferSource.BufferSource bufferSource(final GuiGraphicsExtractor graphics) {
        return EMPTY_SOURCE;
    }

    public static LegacyMultiBufferSource.BufferSource crumblingBufferSource(final RenderBuffers buffers) {
        return EMPTY_SOURCE;
    }

    public static LegacyOutlineBufferSource outlineBufferSource(final RenderBuffers buffers) {
        return EMPTY_OUTLINE;
    }

    public static RenderBuffers renderBuffers(final Minecraft minecraft) {
        return minecraft.gameRenderer.renderBuffers();
    }

    public static RenderTarget mainRenderTarget(final Minecraft minecraft) {
        return minecraft.gameRenderer.mainRenderTarget();
    }

    public static GuiGraphicsExtractor newGuiGraphics(final Minecraft minecraft, final LegacyMultiBufferSource.BufferSource source) {
        return new GuiGraphicsExtractor(minecraft, new net.minecraft.client.renderer.state.gui.GuiRenderState(),
                minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
    }

    public static GuiGraphicsExtractor newGuiGraphics(final Minecraft minecraft, final com.mojang.blaze3d.vertex.PoseStack pose,
            final LegacyMultiBufferSource.BufferSource source) {
        return newGuiGraphics(minecraft, source);
    }

    public static LegacyShaderInstance shader() {
        return null;
    }

    public static LegacyShaderInstance shader(final String name) {
        return null;
    }

    public static LightCoordsUtil lightTexture() {
        return LIGHT;
    }

    public static LightCoordsUtil lightTexture(final net.minecraft.client.renderer.GameRenderer renderer,
            final Minecraft minecraft) {
        return LIGHT;
    }

    public static int fullBlock() {
        return 15;
    }

    public static float lightBrightness(final DimensionType type, final int light) {
        return 1.0F;
    }

    public static void lightTextureClose(final LightCoordsUtil light) {
    }

    public static void lightTextureTick(final LightCoordsUtil light) {
    }

    public static void turnOffLightLayer(final LightCoordsUtil light) {
    }

    public static void turnOnLightLayer(final LightCoordsUtil light) {
    }

    public static void updateLightTexture(final LightCoordsUtil light, final float partialTick) {
    }

    public static float darknessGamma(final LightCoordsUtil light, final float partialTick) {
        return 1.0F;
    }

    public static float darknessScale(final LightCoordsUtil light, final net.minecraft.world.entity.LivingEntity entity,
            final float partialTick, final float gamma) {
        return 1.0F;
    }

    public static int lightColor(final BlockAndTintGetter getter, final BlockPos pos) {
        return LightCoordsUtil.getLightCoords(getter, pos);
    }

    public static int lightColor(final BlockAndTintGetter getter,
            final net.minecraft.world.level.block.state.BlockState state, final BlockPos pos) {
        return LightCoordsUtil.getLightCoords(getter, pos);
    }

    public static void renderShape(final com.mojang.blaze3d.vertex.PoseStack pose,
            final com.mojang.blaze3d.vertex.VertexConsumer consumer, final net.minecraft.world.phys.shapes.VoxelShape shape,
            final double x, final double y, final double z, final float red, final float green, final float blue,
            final float alpha) {
    }

    public static void renderSnowAndRain(final LightCoordsUtil light, final float partialTick, final double x,
            final double y, final double z) {
    }

    public static Camera.NearPlane nearPlane(final Camera camera) {
        return camera.getNearPlane(0.0F);
    }

    public static float partialTickTime(final Camera camera) {
        return camera.getCameraEntityPartialTicks(Minecraft.getInstance().getDeltaTracker());
    }

    public static Vector3f lookVector(final Camera camera) {
        return vector(camera.forwardVector());
    }

    public static Vector3f upVector(final Camera camera) {
        return vector(camera.upVector());
    }

    public static Vector3f leftVector(final Camera camera) {
        return vector(camera.leftVector());
    }

    private static Vector3f vector(final org.joml.Vector3fc value) {
        return value == null ? new Vector3f() : value instanceof Vector3f copy ? copy : new Vector3f(value);
    }

    public static int drawText(final String text, final float x, final float y, final int color, final boolean shadow,
            final Matrix4f matrix, final LegacyMultiBufferSource source, final Font.DisplayMode mode, final int light,
            final int overlay) {
        return 0;
    }

    public static int drawText(final String text, final float x, final float y, final int color, final boolean shadow,
            final Matrix4f matrix, final LegacyMultiBufferSource source, final Font.DisplayMode mode, final int light,
            final int overlay, final boolean seeThrough) {
        return 0;
    }

    public static int drawText(final String text, final float x, final float y, final int color, final boolean shadow,
            final Matrix4f matrix, final LegacyMultiBufferSource source, final Font.DisplayMode mode, final int light,
            final int overlay, final boolean seeThrough, final boolean unused) {
        return 0;
    }

    public static int drawText(final Component text, final float x, final float y, final int color, final boolean shadow,
            final Matrix4f matrix, final LegacyMultiBufferSource source, final Font.DisplayMode mode, final int light,
            final int overlay) {
        return 0;
    }

    public static int drawText(final FormattedCharSequence text, final float x, final float y, final int color,
            final boolean shadow, final Matrix4f matrix, final LegacyMultiBufferSource source, final Font.DisplayMode mode,
            final int light, final int overlay) {
        return 0;
    }

    public static void drawTextOutline(final FormattedCharSequence text, final float x, final float y, final int color,
            final int outlineColor, final Matrix4f matrix, final LegacyMultiBufferSource source, final int light) {
    }

    public static int wordWrapHeight(final Font font, final String text, final int width) {
        return font.lineHeight;
    }

    public static RenderType renderType() {
        return RenderTypes.LINES;
    }

    public static RenderType renderType(final Identifier texture) {
        return RenderTypes.LINES;
    }

    public static RenderType renderType(final Identifier texture, final boolean outline) {
        return RenderTypes.LINES;
    }

    public static RenderType renderType(final Identifier texture, final float u, final float v) {
        return RenderTypes.LINES;
    }

    public static RenderType renderType(final double lineWidth) {
        return RenderTypes.LINES;
    }

    public static RenderType createRenderType(final String name, final VertexFormat format, final PrimitiveTopology mode,
            final int bufferSize, final boolean affectsCrumbling, final boolean sortOnUpload,
            final LegacyRenderType.CompositeState state) {
        return RenderTypes.LINES;
    }

    public static RenderType createRenderType(final String name, final VertexFormat format, final PrimitiveTopology mode,
            final int bufferSize, final LegacyRenderType.CompositeState state) {
        return RenderTypes.LINES;
    }

    public static RenderType newRenderType(final String name, final VertexFormat format, final PrimitiveTopology mode,
            final int bufferSize, final boolean affectsCrumbling, final boolean sortOnUpload, final Runnable setup,
            final Runnable clear) {
        return RenderTypes.LINES;
    }

    public static int bufferSize(final RenderType type) {
        return 262144;
    }

    public static boolean sortOnUpload(final RenderType type) {
        return type.sortOnUpload();
    }

    public static void draw(final RenderType type, final MeshData mesh) {
    }

    public static void setupRenderState(final RenderType type) {
    }

    public static void clearRenderState(final RenderType type) {
    }

    public static LegacyRenderType.CompositeState renderTypeState(final RenderType type) {
        return COMPOSITE_STATE;
    }

    public static PrimitiveTopology lineStrip() {
        return PrimitiveTopology.DEBUG_LINE_STRIP;
    }

    public static int asGLMode(final PrimitiveTopology mode) {
        return 0;
    }

    public static int asGLType(final com.mojang.renderpearl.api.pipeline.IndexType type) {
        return 0;
    }

    public static VertexFormat.Builder vertexFormatBuilder() {
        return VertexFormat.builder(0);
    }

    public static VertexFormat.Builder addElement(final VertexFormat.Builder builder, final String name,
            final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return builder;
    }

    public static VertexFormat.Builder padding(final VertexFormat.Builder builder, final int padding) {
        return builder;
    }

    public static int vertexOffset(final VertexFormat format,
            final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return 0;
    }

    public static boolean contains(final VertexFormat format,
            final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return false;
    }

    public static java.util.List<String> elementAttributeNames(final VertexFormat format) {
        return java.util.List.of();
    }

    public static void bindWrite(final RenderTarget target, final boolean setViewport) {
    }

    public static void unbindWrite(final RenderTarget target) {
    }

    public static void bindRead(final RenderTarget target) {
    }

    public static void unbindRead(final RenderTarget target) {
    }

    public static void clear(final RenderTarget target, final boolean clearColor) {
    }

    public static void setClearColor(final RenderTarget target, final float red, final float green, final float blue,
            final float alpha) {
    }

    public static void setFilterMode(final RenderTarget target, final int filterMode) {
    }

    public static void resize(final RenderTarget target, final int width, final int height, final boolean clear) {
        target.resize(width, height);
    }

    public static int colorTextureId(final RenderTarget target) {
        return 0;
    }

    public static int depthTextureId(final RenderTarget target) {
        return 0;
    }

    public static int frameBufferId(final RenderTarget target) {
        return 0;
    }

    public static int colorTextureIdField(final RenderTarget target) {
        return 0;
    }

    public static int filterMode(final RenderTarget target) {
        return 9728;
    }

    public static boolean useDepth(final RenderTarget target) {
        return target.hasDepth();
    }

    public static int viewWidth(final RenderTarget target) {
        return target.width;
    }

    public static int viewHeight(final RenderTarget target) {
        return target.height;
    }

    public static TextureTarget newTextureTarget(final int width, final int height, final boolean useDepth,
            final boolean clear) {
        if (!RenderSystem.isOnRenderThread()) {
            return null;
        }
        try {
            return new TextureTarget("afterburner legacy target", Math.max(1, width), Math.max(1, height),
                    GpuFormat.RGBA8_UNORM, useDepth ? GpuFormat.D32_FLOAT : null);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    public static boolean noUpdate() {
        return false;
    }

    public static Matrix4f projectionMatrix() {
        return IDENTITY;
    }

    public static Matrix4f modelViewMatrix() {
        return RenderSystem.getModelViewMatrixCopy();
    }

    public static Matrix4f textureMatrix() {
        return IDENTITY;
    }

    public static float[] shaderColor() {
        return WHITE;
    }

    public static float[] shaderFogColor() {
        return WHITE;
    }

    public static float shaderFogStart() {
        return 0.0F;
    }

    public static float shaderFogEnd() {
        return 1.0F;
    }

    public static float shaderLineWidth() {
        return 1.0F;
    }

    public static int shaderTexture(final int unit) {
        return 0;
    }

    public static LegacyShaderInstance currentShader() {
        return null;
    }

    public static VertexSorting vertexSorting() {
        return VertexSorting.DISTANCE_TO_ORIGIN;
    }

    public static int maxTextureSize() {
        return 16384;
    }

    public static boolean onRenderThreadOrInit() {
        return RenderSystem.isOnRenderThread();
    }

    public static LegacyTesselator tesselator() {
        return LegacyTesselator.getInstance();
    }

    public static Vector3f[] shaderLightDirections() {
        return LIGHT_DIRECTIONS;
    }

    public static void noState() {
    }

    public static void noState(final boolean value) {
    }

    public static void noState(final int value) {
    }

    public static void noState(final float value) {
    }

    public static void noState(final double value) {
    }

    public static void noState(final int first, final int second) {
    }

    public static void noState(final int first, final int second, final int third) {
    }

    public static void noState(final int first, final int second, final int third, final int fourth) {
    }

    public static void noState(final int value, final boolean flag) {
    }

    public static void noState(final int first, final int second, final int third, final int fourth, final int fifth,
            final int sixth, final int seventh, final int eighth) {
    }

    public static void noState(final int first, final int second, final int third, final int fourth, final int fifth,
            final int sixth, final int seventh, final int eighth, final java.nio.IntBuffer values) {
    }

    public static void noState(final float first, final float second) {
    }

    public static void noState(final float first, final float second, final float third) {
    }

    public static void noState(final float first, final float second, final float third, final float fourth) {
    }

    public static void noState(final boolean first, final boolean second, final boolean third, final boolean fourth) {
    }

    public static void noState(final long time, final float partialTick) {
    }

    public static void noState(final BlendFactor source, final BlendFactor destination) {
    }

    public static void noState(final BlendFactor sourceColor, final BlendFactor destinationColor,
            final BlendFactor sourceAlpha, final BlendFactor destinationAlpha) {
    }

    public static void noState(final org.joml.Quaternionf rotation) {
    }

    public static void noState(final LegacyLogicOp op) {
    }

    public static void noState(final LegacyRenderCall call) {
    }

    public static void noState(final Runnable task) {
    }

    public static void noState(final LegacyShaderInstance shader) {
    }

    public static void noState(final Matrix4f matrix, final VertexSorting sorting) {
    }

    public static void noState(final Matrix4f matrix) {
    }

    public static void noState(final Vector3f first, final Vector3f second) {
    }

    public static void noState(final int[] values) {
    }

    public static void noState(final java.nio.IntBuffer values) {
    }

    public static void noState(final java.nio.FloatBuffer values) {
    }

    public static void noState(final int location, final boolean transpose, final java.nio.FloatBuffer values) {
    }

    public static int framebufferComplete(final int target) {
        return 36053;
    }

    public static int activeTextureUnit() {
        return 33984;
    }

    public static int zero() {
        return 0;
    }

    public static int zero(final int argument) {
        return 0;
    }

    public static int zero(final BlendFactor factor) {
        return 0;
    }

    public static String emptyString(final int argument) {
        return "";
    }

    public static String emptyString() {
        return "";
    }

    public static void setupShaderLights(final LegacyShaderInstance shader) {
    }
}
