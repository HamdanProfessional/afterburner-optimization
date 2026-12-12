package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.PackHashSidecar;
import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.HttpUtil;
import org.spongepowered.asm.mixin.Mixin;

import java.io.IOException;
import java.nio.file.Path;

@Mixin(HttpUtil.class)
public abstract class NcPackHashMixin {
	@WrapMethod(method = "checkExistingFile")
	private static boolean afterburner$sidecar(Path file, HashFunction hashFunction, HashCode expectedHash, Operation<Boolean> original) throws IOException {
		if (MixinFailures.failed(Features.PACK_HASH_SIDECAR) || !Features.PACK_HASH_SIDECAR.enabled()) return original.call(file, hashFunction, expectedHash);
		return PackHashSidecar.check(file, hashFunction, expectedHash, (f, fn, h) -> original.call(f, fn, h));
	}

	@WrapMethod(method = "updateModificationTime")
	private static void afterburner$restamp(Path file, Operation<Void> original) {
		original.call(file);
		if (!MixinFailures.failed(Features.PACK_HASH_SIDECAR) && Features.PACK_HASH_SIDECAR.enabled()) PackHashSidecar.restamp(file);
	}
}
