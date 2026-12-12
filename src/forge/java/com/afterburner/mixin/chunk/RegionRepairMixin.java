package com.afterburner.mixin.chunk;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.chunk.RegionRepair;
import net.minecraft.world.level.chunk.storage.RegionBitmap;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;

@Mixin(RegionFile.class)
public abstract class RegionRepairMixin {
	@Shadow
	private RegionStorageInfo info;
	@Shadow
	private Path path;
	@Shadow
	private FileChannel file;
	@Shadow
	private IntBuffer offsets;
	@Shadow
	private IntBuffer timestamps;
	@Shadow
	protected RegionBitmap usedSectors;

	@Shadow
	private void writeHeader() throws IOException {
	}

	@Inject(method = "<init>(Lnet/minecraft/world/level/chunk/storage/RegionStorageInfo;Ljava/nio/file/Path;Ljava/nio/file/Path;Lnet/minecraft/world/level/chunk/storage/RegionFileVersion;Z)V",
			at = @At("TAIL"))
	private void afterburner$repair(CallbackInfo ci) {
		if (MixinFailures.failed(Features.REGION_REPAIR)) return;
		RegionRepair.repair(this.path, this.info.type(), this.file, this.offsets, this.timestamps, this.usedSectors, this::writeHeader);
	}
}
