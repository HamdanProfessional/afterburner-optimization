package com.afterburner.client.mixin.network;

import net.minecraft.client.multiplayer.resolver.AddressCheck;
import net.minecraft.client.multiplayer.resolver.ServerAddressResolver;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerNameResolver.class)
public interface ResolverAccessor {
	@Accessor("addressCheck")
	AddressCheck afterburner$addressCheck();

	@Accessor("resolver")
	ServerAddressResolver afterburner$resolver();
}
