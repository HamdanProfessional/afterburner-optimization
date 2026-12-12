package com.afterburner.block;

import com.afterburner.memory.SharedShapes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SupportMemo {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("afterburner");
	private static final Direction[] FACES = Direction.values();
	private static final SupportType[] TYPES = SupportType.values();
	private static final boolean FITS = FACES.length * TYPES.length < 63 && alone();
	private static final long KNOWN = 1L << 63;
	private static final int MAX_SHAPES = 16384;
	private static final Map<VoxelShape, Long> BY_SHAPE = new ConcurrentHashMap<>();
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkSupport");
	private static volatile Last last;
	private static int checked, wrong;

	private record Last(BlockState state, long answers) {
	}

	private SupportMemo() {
	}

	public static boolean isSupporting(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original) {
		if (!FITS || level != EmptyBlockGetter.INSTANCE) return original.call(type, state, level, pos, face);
		Last l = last;
		if (l == null || l.state != state || face.ordinal() == 0 && type.ordinal() == 0) {
			last = l = new Last(state, answers(state, level, pos, original));
		}
		boolean answer = (l.answers >>> (face.ordinal() * TYPES.length + type.ordinal()) & 1) != 0;
		if (CHECK) check(type, state, level, pos, face, original, answer);
		return answer;
	}

	private static boolean alone() {
		try {
			Set<String> classes = new LinkedHashSet<>();
			classes.add(SupportType.class.getName());
			for (SupportType type : TYPES) classes.add(type.getClass().getName());
			for (String name : classes) {
				for (IMixinInfo mixin : Mixins.getMixinsForClass(name)) {
					if (mixin.getConfig().getName().startsWith("afterburner")) continue;
					LOGGER.info("[Afterburner] Faster block setup is off: {} changes the block support checks", mixin.getClassName());
					return false;
				}
			}
		} catch (Throwable ignored) {
		}
		return true;
	}

	private static long answers(BlockState state, BlockGetter level, BlockPos pos, Operation<Boolean> original) {
		VoxelShape shape = state.getBlockSupportShape(level, pos);
		Long known = BY_SHAPE.get(shape);
		if (known != null) return known;
		shape = SharedShapes.same(shape);
		known = BY_SHAPE.get(shape);
		if (known != null) return known;
		long answers = KNOWN;
		for (Direction face : FACES) {
			for (SupportType type : TYPES) {
				if (original.call(type, state, level, pos, face)) answers |= 1L << (face.ordinal() * TYPES.length + type.ordinal());
			}
		}
		if (BY_SHAPE.size() >= MAX_SHAPES) BY_SHAPE.clear();
		BY_SHAPE.put(shape, answers);
		return answers;
	}

	private static synchronized void check(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original, boolean answer) {
		if (face.ordinal() == 0 && type.ordinal() == 0 && ++checked % 1000 == 0) {
			LOGGER.info("[Afterburner] Support check: {} states, {} shapes, {} wrong answers", checked, BY_SHAPE.size(), wrong);
		}
		if (original.call(type, state, level, pos, face) != answer && wrong++ < 20) {
			LOGGER.warn("[Afterburner] Support check: {} {} {} remembered as {}, asked: {}", state, face, type, answer, !answer);
		}
	}
}
