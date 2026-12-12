package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.AllocCheck;
import com.afterburner.worldgen.SectionNbt;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SerializableChunkData.class)
public abstract class AlSectionSaveMixin {
	@WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;store(Ljava/lang/String;Lcom/mojang/serialization/Codec;Ljava/lang/Object;)V"))
	@SuppressWarnings({"unchecked", "rawtypes"})
	private void afterburner$sectionTag(CompoundTag sectionTag, String name, Codec codec, Object value, Operation<Void> original) {
		if (!MixinFailures.failed(Features.ALLOC_CUTS)) {
			PalettedContainerFactory factory = ((SerializableChunkData) (Object) this).containerFactory();
			CompoundTag ours = null;
			if (name.equals("block_states") && codec == factory.blockStatesContainerCodec() && value instanceof PalettedContainer<?> container) {
				ours = SectionNbt.blockStates((PalettedContainer<BlockState>) container, factory.blockStatesStrategy());
			} else if (name.equals("biomes") && codec == factory.biomeContainerCodec() && value instanceof PalettedContainerRO<?> container) {
				ours = SectionNbt.biomes((PalettedContainerRO<Holder<Biome>>) container, factory.biomeStrategy());
			}
			if (ours != null) {
				if (AllocCheck.CHECK) {
					original.call(sectionTag, name, codec, value);
					Tag game = sectionTag.get(name);
					boolean same = SectionNbt.sameAsGame(ours, game);
					AllocCheck.note(AllocCheck.SECTION, same, name);
					if (!same) SectionNbt.log(name, ours, game);
					return;
				}
				sectionTag.put(name, ours);
				return;
			}
		}
		original.call(sectionTag, name, codec, value);
	}
}
