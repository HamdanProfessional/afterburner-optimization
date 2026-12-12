package com.afterburner.mixin.redstone;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.ticks.TickPriority;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicLong;

@Mixin(ComparatorBlock.class)
public abstract class RsComparatorMixin extends DiodeBlock {
	@Unique
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkRsComparator");
	@Unique
	private static final AtomicLong CHECKED = new AtomicLong();
	@Unique
	private static final AtomicLong WRONG = new AtomicLong();
	@Unique
	private static final AtomicLong OURS_NANOS = new AtomicLong();
	@Unique
	private static final AtomicLong VANILLA_NANOS = new AtomicLong();

	@Unique
	private int afterburner$turn;

	protected RsComparatorMixin(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Shadow
	private int calculateOutputSignal(Level level, BlockPos pos, BlockState state) {
		throw new AssertionError();
	}

	@Inject(method = "checkTickOnNeighbor", at = @At("HEAD"), cancellable = true)
	private void afterburner$readOnce(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
		if (MixinFailures.failed(Features.COMPARATOR_READ)) return;
		if (((Object) this).getClass() != ComparatorBlock.class) return;
		if (level.getBlockTicks().willTickThisTick(pos, this)) {
			ci.cancel();
			return;
		}
		TickPriority priority;
		if (CHECK) {
			boolean vanillaFirst = (this.afterburner$turn++ & 1) == 1;
			TickPriority vanilla;
			long t0 = System.nanoTime();
			if (vanillaFirst) {
				vanilla = this.afterburner$vanilla(level, pos, state);
				long t1 = System.nanoTime();
				priority = this.afterburner$decide(level, pos, state);
				this.afterburner$compare(pos, priority, vanilla, System.nanoTime() - t1, t1 - t0);
			} else {
				priority = this.afterburner$decide(level, pos, state);
				long t1 = System.nanoTime();
				vanilla = this.afterburner$vanilla(level, pos, state);
				this.afterburner$compare(pos, priority, vanilla, t1 - t0, System.nanoTime() - t1);
			}
		} else {
			priority = this.afterburner$decide(level, pos, state);
		}
		if (priority != null) {
			level.scheduleTick(pos, this, 2, priority);
		}
		ci.cancel();
	}

	@Unique
	private TickPriority afterburner$decide(Level level, BlockPos pos, BlockState state) {
		int input = this.getInputSignal(level, pos, state);
		int side = input == 0 ? 0 : this.getAlternateSignal(level, pos, state);
		int outputValue = input == 0 ? 0 : side > input ? 0 : state.getValue(ComparatorBlock.MODE) == ComparatorMode.SUBTRACT ? input - side : input;
		int oldValue = level.getBlockEntity(pos) instanceof ComparatorBlockEntity comparatorBlockEntity ? comparatorBlockEntity.getOutputSignal() : 0;
		boolean schedule = outputValue != oldValue;
		if (!schedule) {
			boolean turnOn = input != 0 && (input > side || input == side && state.getValue(ComparatorBlock.MODE) == ComparatorMode.COMPARE);
			schedule = state.getValue(ComparatorBlock.POWERED) != turnOn;
		}
		return schedule ? (this.shouldPrioritize(level, pos, state) ? TickPriority.HIGH : TickPriority.NORMAL) : null;
	}

	@Unique
	private TickPriority afterburner$vanilla(Level level, BlockPos pos, BlockState state) {
		int outputValue = this.calculateOutputSignal(level, pos, state);
		int oldValue = level.getBlockEntity(pos) instanceof ComparatorBlockEntity comparatorBlockEntity ? comparatorBlockEntity.getOutputSignal() : 0;
		if (outputValue != oldValue || state.getValue(ComparatorBlock.POWERED) != this.shouldTurnOn(level, pos, state)) {
			return this.shouldPrioritize(level, pos, state) ? TickPriority.HIGH : TickPriority.NORMAL;
		}
		return null;
	}

	@Unique
	private void afterburner$compare(BlockPos pos, TickPriority ours, TickPriority vanilla, long oursNanos, long vanillaNanos) {
		OURS_NANOS.addAndGet(oursNanos);
		VANILLA_NANOS.addAndGet(vanillaNanos);
		CHECKED.incrementAndGet();
		if (vanilla != ours && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Comparator check failed at {}: schedules {}, vanilla {}", pos, ours, vanilla);
		}
		if (CHECKED.get() % 2000 == 0) {
			Afterburner.LOGGER.info("Comparator check: {} compared, {} different; ns per call: ours {}, vanilla {}", CHECKED.get(), WRONG.get(), OURS_NANOS.get() / CHECKED.get(), VANILLA_NANOS.get() / CHECKED.get());
		}
	}
}
