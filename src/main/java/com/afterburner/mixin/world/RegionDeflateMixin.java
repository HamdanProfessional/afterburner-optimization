package com.afterburner.mixin.world;

import com.afterburner.world.RegionDeflate;
import java.io.OutputStream;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.world.chunk.storage.RegionFile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RegionFile.class)
public abstract class RegionDeflateMixin {
	@Redirect(method = "getChunkDataOutputStream", at = @At(value = "NEW", target = "java/util/zip/DeflaterOutputStream"))
	private DeflaterOutputStream ab$reused(OutputStream out) {
		return RegionDeflate.stream(out);
	}
}
