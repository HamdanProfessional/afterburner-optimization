package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.CheckCounter;
import com.afterburner.client.render.SectionStateGrid;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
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
public abstract class SectionGridMixin implements SectionStateGrid.Held {
	@Unique
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkSectionGrid");
	@Unique
	private static final CheckCounter COUNTER = new CheckCounter("sectionGrid");
	@Unique
	private static final boolean BULK_MIDDLE = !"false".equals(System.getProperty("afterburner.gridBulkMiddle"));
	@Unique
	private static final int MIDDLE = 13;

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
		if (grid == null) afterburner$grid = grid = afterburner$fillGrid(SectionStateGrid.spare());
		int i = SectionStateGrid.indexOf(pos.getX(), pos.getY(), pos.getZ(), minSectionX, minSectionY, minSectionZ);
		return i < 0 ? null : grid[i];
	}

	@Unique
	@SuppressWarnings("unchecked")
	private BlockState[] afterburner$fillGrid(BlockState[] grid) {
		if (BULK_MIDDLE) {
			SectionCopyAccessor middle = (SectionCopyAccessor) sections[MIDDLE];
			if (!middle.afterburner$debug()) {
				try {
					PalettedContainer<BlockState> states = middle.afterburner$states();
					boolean done;
					if (states == null) {
						SectionStateGrid.fillMiddle(grid, Blocks.AIR.defaultBlockState());
						done = true;
					} else {
						PalettedContainer.Data<?> data = ((PalettedDataAccessor) states).afterburner$data();
						done = SectionStateGrid.fillMiddle(grid, data.storage(), (Palette<BlockState>) data.palette());
					}
					if (done) {
						SectionStateGrid.fillShell(grid, sections, minSectionX, minSectionY, minSectionZ);
						return grid;
					}
				} catch (RuntimeException e) {
				}
			}
		}
		return SectionStateGrid.fill(grid, sections, minSectionX, minSectionY, minSectionZ);
	}

	@Override
	public void afterburner$releaseGrid() {
		BlockState[] grid = afterburner$grid;
		if (grid == null) return;
		afterburner$grid = null;
		SectionStateGrid.giveBack(grid);
	}

	@Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
	private void afterburner$state(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
		if (CHECK || MixinFailures.failed(Features.SECTION_STATE_GRID)) return;
		BlockState state = afterburner$gridState(pos);
		if (state != null) cir.setReturnValue(state);
	}

	@ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
	private BlockState afterburner$stateCheck(BlockState expected, @Local(argsOnly = true) BlockPos pos) {
		if (!CHECK || MixinFailures.failed(Features.SECTION_STATE_GRID)) return expected;
		BlockState state = afterburner$gridState(pos);
		if (state == null) return expected;
		if (expected == state) COUNTER.same();
		else COUNTER.differs(() -> pos + ": grid " + state + ", region " + expected);
		return expected;
	}

	@Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
	private void afterburner$fluid(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
		if (MixinFailures.failed(Features.SECTION_STATE_GRID)) return;
		cir.setReturnValue(((RenderSectionRegion) (Object) this).getBlockState(pos).getFluidState());
	}
}
