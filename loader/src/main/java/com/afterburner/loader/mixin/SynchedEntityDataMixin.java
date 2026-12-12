package com.afterburner.loader.mixin;

import com.afterburner.loader.forge.LiveEntityData;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SynchedEntityData.class)
abstract class SynchedEntityDataMixin {
    @Shadow
    @Final
    private SyncedDataHolder entity;

    @Shadow
    @Final
    @Mutable
    private SynchedEntityData.DataItem<?>[] itemsById;

    @ModifyVariable(method = "getItem", at = @At("HEAD"), argsOnly = true)
    private EntityDataAccessor<?> afterburnerLoader$reachLiveData(final EntityDataAccessor<?> accessor) {
        if (accessor.id() >= this.itemsById.length) {
            this.itemsById = LiveEntityData.grow(this.entity, this.itemsById);
        }
        return accessor;
    }

    @ModifyVariable(method = "assignValues", at = @At("HEAD"), argsOnly = true)
    private List<SynchedEntityData.DataValue<?>> afterburnerLoader$reachLiveValues(final List<SynchedEntityData.DataValue<?>> values) {
        for (final SynchedEntityData.DataValue<?> value : values) {
            if (value.id() >= this.itemsById.length) {
                this.itemsById = LiveEntityData.grow(this.entity, this.itemsById);
                break;
            }
        }
        return values;
    }
}
