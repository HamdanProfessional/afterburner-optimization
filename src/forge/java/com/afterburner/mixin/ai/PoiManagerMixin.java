package com.afterburner.mixin.ai;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.ai.AiCheck;
import com.afterburner.ai.PoiColumns;
import com.afterburner.ai.PoiSquare;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import org.spongepowered.asm.mixin.Mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Spliterators;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

@Mixin(PoiManager.class)
public abstract class PoiManagerMixin {
	@WrapMethod(method = "getInSquare")
	private Stream<PoiRecord> afterburner$getInSquare(Predicate<Holder<PoiType>> predicate, BlockPos center, int radius,
			PoiManager.Occupancy occupancy, Operation<Stream<PoiRecord>> original) {
		if (MixinFailures.failed(Features.FAST_MOB_AI)) return original.call(predicate, center, radius, occupancy);
		if (radius < 0) return original.call(predicate, center, radius, occupancy);
		PoiSquare square = new PoiSquare((PoiColumns) this, predicate, center, radius, occupancy.getTest());
		if (!AiCheck.ENABLED) return StreamSupport.stream(square, false);
		List<PoiRecord> expected = original.call(predicate, center, radius, occupancy).toList();
		List<PoiRecord> found = new ArrayList<>();
		square.forEachRemaining(found::add);
		AiCheck.result("poi", expected.equals(found), "vanilla " + expected.size() + " records, got " + found.size() + " around " + center);
		return StreamSupport.stream(Spliterators.spliteratorUnknownSize(found.iterator(), 0), false);
	}

	@WrapMethod(method = "getInRange")
	private Stream<PoiRecord> afterburner$getInRange(Predicate<Holder<PoiType>> predicate, BlockPos center, int radius,
			PoiManager.Occupancy occupancy, Operation<Stream<PoiRecord>> original) {
		if (MixinFailures.failed(Features.FAST_MOB_AI)) return original.call(predicate, center, radius, occupancy);
		if (radius < 0) return original.call(predicate, center, radius, occupancy);
		PoiSquare range = new PoiSquare((PoiColumns) this, predicate, center, radius, occupancy.getTest(), true);
		if (!AiCheck.ENABLED) return StreamSupport.stream(range, false);
		List<PoiRecord> expected = original.call(predicate, center, radius, occupancy).toList();
		List<PoiRecord> found = new ArrayList<>();
		range.forEachRemaining(found::add);
		AiCheck.result("poi", expected.equals(found), "vanilla " + expected.size() + " records in range, got " + found.size() + " around " + center);
		return StreamSupport.stream(Spliterators.spliteratorUnknownSize(found.iterator(), 0), false);
	}
}
