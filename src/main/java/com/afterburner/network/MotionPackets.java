package com.afterburner.network;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoveSimulationType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.player.Player;

import java.util.Set;

public final class MotionPackets {
	private static final Set<Class<?>> KEPT = Set.of(
			Bat.class, Axolotl.class, Bee.class, Camel.class, Chicken.class, Dolphin.class, AbstractHorse.class, AbstractFish.class,
			Fox.class, Frog.class, IronGolem.class, AbstractNautilus.class, Panda.class, Parrot.class, Rabbit.class, Sheep.class,
			Sniffer.class, Squid.class, Turtle.class, Wolf.class, EnderDragon.class, WitherBoss.class, Blaze.class, Ghast.class,
			Guardian.class, Phantom.class, Shulker.class, Strider.class, Vex.class, Witch.class, Breeze.class, AbstractCubeMob.class,
			Drowned.class, HappyGhast.class);

	private static final ClassValue<Boolean> KEEPS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			for (Class<?> c = type; c != null; c = c.getSuperclass()) {
				if (KEPT.contains(c)) return true;
			}
			return false;
		}
	};

	private MotionPackets() {
	}

	public static boolean unused(Entity entity) {
		return entity instanceof LivingEntity living && !(entity instanceof Player) && !living.isFallFlying()
				&& !living.isVehicle() && !living.isPassenger() && living.getControllingPassenger() == null && !living.isClientAuthoritative()
				&& living.getMoveSimulationType() == MoveSimulationType.AUTHORITATIVE_SIDE && !KEEPS.get(entity.getClass());
	}
}
