package com.afterburner.mixin.network;

import java.util.zip.Deflater;
import net.minecraft.network.NettyCompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NettyCompressionEncoder.class)
public abstract class CompressionLevelMixin {
	@Unique
	private static final int AB$LEVEL = Math.max(1, Math.min(9, Integer.getInteger("afterburner.compressionLevel", 4)));

	@Redirect(method = "<init>", at = @At(value = "NEW", target = "java/util/zip/Deflater"))
	private static Deflater ab$level() {
		return new Deflater(AB$LEVEL);
	}
}
