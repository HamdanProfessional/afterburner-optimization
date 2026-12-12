package com.afterburner.mixin.memory;

import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PalettedContainer.class)
public abstract class SaveBuffersMixin {
	private static final ThreadLocal<int[]> AFTERBURNER$BUFFER = ThreadLocal.withInitial(() -> new int[4096]);

	@Inject(method = "reencodeContents", at = @At("HEAD"), cancellable = true)
	private static <T> void afterburner$reuseBuffer(BitStorage storage, Palette<T> oldPalette, Palette<T> newPalette, CallbackInfoReturnable<int[]> cir) {
		int size = storage.getSize();
		int[] buffer = AFTERBURNER$BUFFER.get();
		if (buffer.length < size) AFTERBURNER$BUFFER.set(buffer = new int[size]);
		storage.unpack(buffer);
		PaletteResize<T> dummyResizer = PaletteResize.noResizeExpected();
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
		cir.setReturnValue(buffer);
	}
}
