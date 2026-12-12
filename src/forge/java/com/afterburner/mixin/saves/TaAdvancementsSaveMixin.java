package com.afterburner.mixin.saves;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.saves.SaveSkip;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.OpenOption;
import java.nio.file.Path;

@Mixin(PlayerAdvancements.class)
public abstract class TaAdvancementsSaveMixin {
	@Unique
	private final SaveSkip.Memo afterburner$memo = new SaveSkip.Memo();

	@WrapOperation(method = "save", at = @At(value = "INVOKE", target = "Ljava/nio/file/Files;newBufferedWriter(Ljava/nio/file/Path;Ljava/nio/charset/Charset;[Ljava/nio/file/OpenOption;)Ljava/io/BufferedWriter;"))
	private BufferedWriter afterburner$writeIfChanged(Path file, Charset charset, OpenOption[] options, Operation<BufferedWriter> original) throws IOException {
		if (MixinFailures.failed(Features.SKIP_UNCHANGED_SAVES)) return original.call(file, charset, options);
		return SaveSkip.deferred(file, afterburner$memo);
	}
}
