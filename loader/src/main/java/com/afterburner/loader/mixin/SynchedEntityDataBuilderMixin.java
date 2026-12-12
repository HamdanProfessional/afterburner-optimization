package com.afterburner.loader.mixin;

import com.afterburner.loader.forge.LiveEntityData;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SynchedEntityData.Builder.class)
abstract class SynchedEntityDataBuilderMixin {
    @Shadow
    @Final
    private SyncedDataHolder entity;

    @Shadow
    @Final
    private SynchedEntityData.DataItem<?>[] itemsById;

    @Inject(method = "build", at = @At("HEAD"))
    private void afterburnerLoader$fillLiveGaps(final CallbackInfoReturnable<SynchedEntityData> callback) {
        LiveEntityData.fillGaps(this.entity, this.itemsById);
    }
}
