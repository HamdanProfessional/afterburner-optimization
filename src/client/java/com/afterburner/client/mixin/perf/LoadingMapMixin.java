package com.afterburner.client.mixin.perf;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
public abstract class LoadingMapMixin {
	@Shadow
	@Final
	private static Object2IntMap<ChunkStatus> COLORS;

	@Inject(method = "extractChunksForRendering", at = @At("HEAD"), cancellable = true)
	private static void afterburner$runs(GuiGraphicsExtractor graphics, int xCenter, int yCenter, int size, int margin, ChunkLoadStatusView statusView,
			CallbackInfo ci) {
		if (margin != 0 || MixinFailures.failed(Features.FAST_GUI)) return;
		ci.cancel();
		int diameter = statusView.radius() * 2 + 1;
		int totalWidth = diameter * size;
		int xStart = xCenter - totalWidth / 2;
		int yStart = yCenter - totalWidth / 2;
		if (Minecraft.getInstance().debugEntries.isCurrentlyEnabled(DebugScreenEntries.VISUALIZE_CHUNKS_ON_SERVER)) {
			int centerWidth = size / 2 + 1;
			graphics.fill(xCenter - centerWidth, yCenter - centerWidth, xCenter + centerWidth, yCenter + centerWidth, -65536);
		}
		for (int z = 0; z < diameter; z++) {
			int top = yStart + z * size;
			int x = 0;
			while (x < diameter) {
				int color = ARGB.opaque(COLORS.getInt(statusView.get(x, z)));
				int end = x + 1;
				while (end < diameter && ARGB.opaque(COLORS.getInt(statusView.get(end, z))) == color) end++;
				graphics.fill(xStart + x * size, top, xStart + end * size, top + size, color);
				x = end;
			}
		}
	}
}
