package com.afterburner.loader.content.fluid;

import org.jspecify.annotations.Nullable;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import com.afterburner.loader.api.content.FluidBehaviors;
import com.afterburner.loader.content.FluidSlot;
import com.afterburner.loader.content.HotCalls;
import com.afterburner.loader.content.block.BlockLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraftforge.fluids.FluidType;

import java.util.function.Supplier;

public class SlotLiquidBlock extends LiquidBlock {
    private final FluidSlot slot;

    public SlotLiquidBlock(final FluidSlot slot, final Supplier<? extends FlowingFluid> fluid, final Properties properties) {
        super(fluid, properties);
        this.slot = slot;
    }

    @Override
    public MutableComponent getName() {
        final Identifier hot = slot.hotId();
        if (hot == null) {
            return Component.translatableWithFallback("fluid_type.afterburner_loader.unused", "Unused Afterburner Fluid");
        }
        final String fallback = slot.spec().name != null ? slot.spec().name : BlockLogic.titleCase(hot.getPath());
        return Component.translatableWithFallback("block." + hot.getNamespace() + "." + hot.getPath(), fallback);
    }

    @Override
    public ItemStack pickupBlock(final @Nullable LivingEntity user, final LevelAccessor level, final BlockPos pos,
                                 final BlockState state) {
        return getFluid().getBucket() == Items.AIR ? ItemStack.EMPTY : super.pickupBlock(user, level, pos, state);
    }

    @Override
    protected void entityInside(final BlockState state, final Level level, final BlockPos pos, final Entity entity,
                                final InsideBlockEffectApplier effectApplier, final boolean isPrecise) {
        super.entityInside(state, level, pos, entity, effectApplier, isPrecise);
        if (!slot.isBound()) {
            return;
        }
        if (slot.spec().burnsEntities && !entity.fireImmune() && !level.isClientSide()) {
            entity.lavaIgnite();
            entity.lavaHurt();
        }
        final FluidType type = slot.type();
        if (entity.fallDistance > 0.0 && type != null && entity.isInFluidType(type)) {
            entity.fallDistance *= entity.getFluidFallDistanceModifier(type);
        }
        final FluidBehaviors.EntityInside callback = slot.behaviors().onEntityInside;
        if (callback != null) {
            try {
                callback.inside(level, pos, state.getFluidState(), entity);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onEntityInside", t);
            }
        }
    }
}
