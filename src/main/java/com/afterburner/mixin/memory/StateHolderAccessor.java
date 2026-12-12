package com.afterburner.mixin.memory;

import com.google.common.collect.Table;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StateHolder.class)
public interface StateHolderAccessor {
	@Accessor("values")
	Reference2ObjectArrayMap<Property<?>, Comparable<?>> afterburner$values();

	@Mutable
	@Accessor("values")
	void afterburner$values(Reference2ObjectArrayMap<Property<?>, Comparable<?>> values);

	@Accessor("neighbours")
	Table<Property<?>, Comparable<?>, Object> afterburner$neighbours();

	@Accessor("neighbours")
	void afterburner$neighbours(Table<Property<?>, Comparable<?>, Object> neighbours);
}
