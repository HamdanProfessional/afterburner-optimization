package com.afterburner.loader.mixin;

import com.afterburner.loader.command.StandInArguments;
import com.mojang.brigadier.arguments.ArgumentType;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ArgumentTypeInfos.class)
abstract class ArgumentTypeInfosMixin {
    @Inject(method = "unpack", at = @At("HEAD"), cancellable = true)
    private static <A extends ArgumentType<?>> void afterburnerLoader$standIn(final A argument,
            final CallbackInfoReturnable<ArgumentTypeInfo.Template<A>> callback) {
        if (!ArgumentTypeInfos.isClassRecognized(argument.getClass())) {
            callback.setReturnValue(StandInArguments.template(argument));
        }
    }
}
