package com.afterburner.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class TickerCleanupMixin {
	@Shadow
	@Final
	public List<TileEntity> tickableTileEntities;
	@Unique
	private final Set<TileEntity> ab$dropped = Collections.newSetFromMap(new IdentityHashMap<>());

	@WrapOperation(method = "updateEntities", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;remove()V"))
	private void ab$later(Iterator<TileEntity> iterator, Operation<Void> original, @Local TileEntity tileEntity) {
		ab$dropped.add(tileEntity);
	}

	@Inject(method = "updateEntities", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
			target = "Lnet/minecraft/world/World;processingLoadedTiles:Z", ordinal = 1))
	private void ab$sweep(CallbackInfo ci) {
		if (!ab$dropped.isEmpty()) {
			tickableTileEntities.removeIf(ab$dropped::contains);
			ab$dropped.clear();
		}
	}
}
