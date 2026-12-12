package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyToolTables;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockTransformer.class)
abstract class LegacyToolTablesMixin {
    @Inject(method = "transformBlock(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void afterburnerLoader$legacyTables(final UseOnContext context, final CallbackInfoReturnable<InteractionResult> cir) {
        if (!LegacyToolTables.inUse()) {
            return;
        }
        final BlockTransformer extra = LegacyToolTables.extra(context.getItemInHand().get(DataComponents.BLOCK_TRANSFORMER));
        if (extra == null || extra == (Object) this) {
            return;
        }
        final InteractionResult result = LegacyToolTables.apply(extra, context);
        if (!(result instanceof InteractionResult.Pass)) {
            cir.setReturnValue(result);
        }
    }
}
