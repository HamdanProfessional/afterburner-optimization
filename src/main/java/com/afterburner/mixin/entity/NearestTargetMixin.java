package com.afterburner.mixin.entity;

import com.afterburner.entity.NearestFirst;
import java.util.Comparator;
import java.util.List;
import net.minecraft.entity.ai.EntityAIFindEntityNearest;
import net.minecraft.entity.ai.EntityAIFindEntityNearestPlayer;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({EntityAINearestAttackableTarget.class, EntityAIFindEntityNearest.class, EntityAIFindEntityNearestPlayer.class})
public abstract class NearestTargetMixin {
	@SuppressWarnings("rawtypes")
	@Redirect(method = "shouldExecute",
			at = @At(value = "INVOKE", target = "Ljava/util/Collections;sort(Ljava/util/List;Ljava/util/Comparator;)V"))
	private void ab$nearestFirst(List list, Comparator comparator) {
		NearestFirst.nearestFirst(list, comparator);
	}
}
