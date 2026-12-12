package com.afterburner.mixin.memory;

import com.afterburner.memory.ReencodeBuffers;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

@Mixin(PalettedContainer.class)
public abstract class SaveBuffersMixin {
	@Inject(method = "reencodeContents", at = @At("HEAD"), cancellable = true)
	private static <T> void afterburner$reuseBuffer(BitStorage storage, Palette<T> oldPalette, Palette<T> newPalette, CallbackInfoReturnable<int[]> cir) {
		int size = storage.getSize();
		ReencodeBuffers buffers = ReencodeBuffers.get();
		int[] buffer = buffers.ids;
		if (buffer.length < size) buffers.ids = buffer = new int[size];
		storage.unpack(buffer);
		PaletteResize<T> dummyResizer = PaletteResize.noResizeExpected();
		int[] newIds = buffers.newIds;
		int known = oldPalette.getSize();
		if (known >= 0 && known <= newIds.length) {
			Arrays.fill(newIds, 0, known, -1);
			for (int index = 0; index < size; index++) {
				int id = buffer[index];
				int written;
				if (id >= 0 && id < known) {
					written = newIds[id];
					if (written < 0) newIds[id] = written = newPalette.idFor(oldPalette.valueFor(id), dummyResizer);
				} else {
					written = newPalette.idFor(oldPalette.valueFor(id), dummyResizer);
				}
				buffer[index] = written;
			}
		} else {
			int lastReadId = -1;
			int lastWrittenId = -1;
			for (int index = 0; index < size; index++) {
				int id = buffer[index];
				if (id != lastReadId) {
					lastReadId = id;
					lastWrittenId = newPalette.idFor(oldPalette.valueFor(id), dummyResizer);
				}
				buffer[index] = lastWrittenId;
			}
		}
		cir.setReturnValue(buffer);
	}
}
