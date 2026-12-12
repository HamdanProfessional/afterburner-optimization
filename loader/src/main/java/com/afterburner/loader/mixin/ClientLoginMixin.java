package com.afterburner.loader.mixin;

import com.afterburner.loader.client.LastLogin;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientLoginMixin {
    @Inject(method = "handleLogin", at = @At("TAIL"), require = 0)
    private void afterburner_loader$keepLogin(final ClientboundLoginPacket packet, final CallbackInfo callback) {
        LastLogin.set((ClientPacketListener) (Object) this, packet);
    }
}
