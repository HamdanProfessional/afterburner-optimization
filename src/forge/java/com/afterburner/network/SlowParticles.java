package com.afterburner.network;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;

public final class SlowParticles {
	private static final int PER_TICK = 100;
	private static final Set<ParticleType<?>> DECORATIVE = Set.of(
			ParticleTypes.HAPPY_VILLAGER, ParticleTypes.ANGRY_VILLAGER, ParticleTypes.HEART, ParticleTypes.NOTE, ParticleTypes.CRIT,
			ParticleTypes.ENCHANTED_HIT, ParticleTypes.SMOKE, ParticleTypes.LARGE_SMOKE, ParticleTypes.POOF, ParticleTypes.CLOUD,
			ParticleTypes.SPLASH, ParticleTypes.BUBBLE, ParticleTypes.WITCH, ParticleTypes.SWEEP_ATTACK, ParticleTypes.ENCHANT,
			ParticleTypes.SQUID_INK, ParticleTypes.SNEEZE);
	private static final AttributeKey<long[]> SENT = AttributeKey.valueOf("afterburner_particles");

	private SlowParticles() {
	}

	public static boolean drop(ServerPlayer player, Packet<?> packet) {
		if (!(packet instanceof ClientboundLevelParticlesPacket particles) || particles.isOverrideLimiter() || particles.alwaysShow()) return false;
		Channel channel = player.connection.getConnection().channel();
		if (!SlowLinks.slow(channel)) return false;
		if (DECORATIVE.contains(particles.getParticle().getType())) return true;
		long[] sent = channel.attr(SENT).get();
		if (sent == null) {
			channel.attr(SENT).setIfAbsent(new long[2]);
			sent = channel.attr(SENT).get();
		}
		long tick = player.level().getGameTime();
		synchronized (sent) {
			if (sent[0] != tick) {
				sent[0] = tick;
				sent[1] = 0;
			}
			sent[1] += Math.max(1, particles.getCount());
			return sent[1] > PER_TICK;
		}
	}
}
