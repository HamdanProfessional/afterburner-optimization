package com.afterburner.mixin.saves;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.saves.SaveSkip;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.stats.ServerStatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.io.IOException;

@Mixin(ServerStatsCounter.class)
public abstract class TaStatsSaveMixin {
	@Unique
	private final SaveSkip.Memo afterburner$memo = new SaveSkip.Memo();

	@WrapOperation(method = "save", at = @At(value = "INVOKE", target = "Lorg/apache/commons/io/FileUtils;writeStringToFile(Ljava/io/File;Ljava/lang/String;)V"))
	private void afterburner$writeIfChanged(File file, String text, Operation<Void> original) throws IOException {
		if (MixinFailures.failed(Features.SKIP_UNCHANGED_SAVES)) {
			original.call(file, text);
			return;
		}
		SaveSkip.write(file.toPath(), text, afterburner$memo);
	}
}
