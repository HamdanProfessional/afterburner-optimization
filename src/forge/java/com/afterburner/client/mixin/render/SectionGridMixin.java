package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.CheckCounter;
import com.afterburner.client.render.SectionStateGrid;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSectionRegion.class)
public abstract class SectionGridMixin {
	@Unique
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkSectionGrid");
	@Unique
	private static final CheckCounter COUNTER = new CheckCounter("sectionGrid");

	@Shadow
	@Final
	private int minSectionX;
	@Shadow
	@Final
	private int minSectionY;
	@Shadow
	@Final
	private int minSectionZ;
	@Shadow
	@Final
	private SectionCopy[] sections;

	@Unique
	private BlockState @Nullable [] afterburner$grid;

	@Unique
	private BlockState afterburner$gridState(BlockPos pos) {
		BlockState[] grid = afterburner$grid;
		if (grid == null) afterburner$grid = grid = SectionStateGrid.fill(sections, minSectionX, minSectionY, minSectionZ);
		int i = SectionStateGrid.indexOf(pos.getX(), pos.getY(), pos.getZ(), minSectionX, minSectionY, minSectionZ);
		return i < 0 ? null : grid[i];
	}

	@Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
	private void afterburner$state(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
		if (CHECK || MixinFailures.failed(Features.SECTION_STATE_GRID)) return;
		BlockState state = afterburner$gridState(pos);
		if (state != null) cir.setReturnValue(state);
	}

	@Inject(method = "getBlockState", at = @At("RETURN"))
	private void afterburner$stateCheck(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
		if (!CHECK || MixinFailures.failed(Features.SECTION_STATE_GRID)) return;
		BlockState state = afterburner$gridState(pos);
		if (state == null) return;
		BlockState expected = cir.getReturnValue();
		if (expected == state) COUNTER.same();
		else COUNTER.differs(() -> pos + ": grid " + state + ", region " + expected);
	}

	@Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
	private void afterburner$fluid(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
		if (MixinFailures.failed(Features.SECTION_STATE_GRID)) return;
		cir.setReturnValue(((RenderSectionRegion) (Object) this).getBlockState(pos).getFluidState());
	}
}
