package com.afterburner.mixin.collision;

import com.afterburner.collision.EntityBumps;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

@Mixin(Level.class)
public abstract class EntityCollisionsMixin implements EntityGetter {
	@Override
	public List<VoxelShape> getEntityCollisions(@Nullable Entity source, AABB testArea) {
		return EntityBumps.collisions((Level) (Object) this, source, testArea);
	}
}
