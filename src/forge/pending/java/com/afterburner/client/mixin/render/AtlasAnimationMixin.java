package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.texture.AtlasFrames;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SpriteContents.AnimationState.class)
public class AtlasAnimationMixin implements AtlasFrames {
	@Shadow
	private int frame;
	@Shadow
	@Final
	private SpriteContents.AnimatedTexture animationInfo;
	@Shadow
	@Final
	private Int2ObjectMap<GpuTextureView> frameTexturesByIndex;

	@Override
	public int afterburner$frameIndex() {
		return animationInfo.frames.get(frame).index();
	}

	@Override
	public IntList afterburner$uniqueFrames() {
		return animationInfo.getUniqueFrames();
	}

	@Override
	public int afterburner$rowSize() {
		return animationInfo.frameRowSize;
	}

	@Override
	public boolean afterburner$interpolates() {
		boolean stepped = Features.STEPPED_ANIMATIONS.enabled() && !MixinFailures.failed(Features.STEPPED_ANIMATIONS);
		return animationInfo.interpolateFrames && !stepped;
	}

	@Override
	public void afterburner$releaseFrames() {
		for (GpuTextureView view : frameTexturesByIndex.values()) {
			view.texture().close();
			view.close();
		}
		frameTexturesByIndex.clear();
	}
}
