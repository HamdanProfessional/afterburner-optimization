package com.afterburner.mixin.world;

import com.afterburner.world.CollisionEvents;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(World.class)
public abstract class CollisionEventsMixin {
	@Redirect(method = "getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;ZLjava/util/List;)Z",
			at = @At(value = "INVOKE", remap = false,
					target = "Lnet/minecraftforge/event/ForgeEventFactory;gatherCollisionBoxes(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;Ljava/util/List;)Z"),
			require = 0)
	private boolean ab$gather(World world, Entity entity, AxisAlignedBB box, List<AxisAlignedBB> out) {
		if (CollisionEvents.unheard()) return out.isEmpty();
		return ForgeEventFactory.gatherCollisionBoxes(world, entity, box, out);
	}

	@Redirect(method = "getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;",
			at = @At(value = "INVOKE", remap = false,
					target = "Lnet/minecraftforge/fml/common/eventhandler/EventBus;post(Lnet/minecraftforge/fml/common/eventhandler/Event;)Z"),
			require = 0)
	private boolean ab$post(EventBus bus, Event event) {
		if (bus == MinecraftForge.EVENT_BUS && CollisionEvents.unheard()) return false;
		return bus.post(event);
	}
}
