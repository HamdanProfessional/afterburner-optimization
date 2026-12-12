package com.afterburner.loader.content.fluid;

import com.afterburner.loader.content.FluidSlot;
import com.afterburner.loader.content.block.BlockLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;

import java.util.function.Consumer;

public class SlotFluidType extends FluidType {
    private final FluidSlot slot;

    public SlotFluidType(final FluidSlot slot) {
        super(Properties.create()
                .descriptionId("fluid_type.afterburner_loader." + slot.id().getPath())
                .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY));
        this.slot = slot;
    }

    public FluidSlot slot() {
        return slot;
    }

    @Override
    public Component getDescription() {
        final Identifier hot = slot.hotId();
        if (hot == null) {
            return Component.translatableWithFallback("fluid_type.afterburner_loader.unused", "Unused Afterburner Fluid");
        }
        final String fallback = slot.spec().name != null ? slot.spec().name : BlockLogic.titleCase(hot.getPath());
        return Component.translatableWithFallback("fluid_type." + hot.getNamespace() + "." + hot.getPath(), fallback);
    }

    @Override
    public int getLightLevel() {
        return slot.spec().light;
    }

    @Override
    public int getDensity() {
        return slot.spec().density;
    }

    @Override
    public int getTemperature() {
        return slot.spec().temperature;
    }

    @Override
    public int getViscosity() {
        return slot.spec().viscosity;
    }

    @Override
    public double motionScale(final Entity entity) {
        return slot.spec().motionScale;
    }

    @Override
    public boolean canSwim(final Entity entity) {
        return slot.spec().canSwim;
    }

    @Override
    public boolean canDrownIn(final LivingEntity entity) {
        return slot.spec().canDrown;
    }

    @Override
    public boolean canExtinguish(final Entity entity) {
        return slot.spec().canExtinguish;
    }

    @Override
    public boolean canHydrate(final Entity entity) {
        return slot.spec().canHydrate;
    }

    @Override
    public boolean canHydrate(final FluidState state, final BlockGetter getter, final BlockPos pos,
                              final BlockState source, final BlockPos sourcePos) {
        return slot.spec().canHydrate;
    }

    @Override
    public boolean canHydrate(final FluidStack stack) {
        return slot.spec().canHydrate;
    }

    @Override
    public float getFallDistanceModifier(final Entity entity) {
        return slot.spec().fallDistanceModifier;
    }

    @Override
    public boolean supportsBoating(final AbstractBoat boat) {
        return slot.spec().supportsBoating;
    }

    @Override
    public boolean canConvertToSource(final FluidState state, final LevelReader reader, final BlockPos pos) {
        return slot.spec().infinite;
    }

    @Override
    public void initializeClient(final Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(com.afterburner.loader.client.content.ClientFluidExtensions.create(this));
    }
}
