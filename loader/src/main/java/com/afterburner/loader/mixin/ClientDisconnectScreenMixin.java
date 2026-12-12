package com.afterburner.loader.mixin;

import com.afterburner.loader.client.ServerModsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ClientDisconnectScreenMixin {
    @Shadow
    @Final
    protected Connection connection;
    @Shadow
    @Final
    protected @Nullable ServerData serverData;
    @Shadow
    @Final
    protected @Nullable Screen postDisconnectScreen;

    @Inject(method = "createDisconnectScreen", at = @At("HEAD"), cancellable = true, require = 0)
    private void afterburner_loader$offerServerMods(final DisconnectionDetails details,
                                                   final CallbackInfoReturnable<Screen> callback) {
        final Screen parent = postDisconnectScreen != null ? postDisconnectScreen : new JoinMultiplayerScreen(new TitleScreen());
        final Screen offer = ServerModsScreen.offer(connection, parent, serverData, details.reason());
        if (offer != null) {
            callback.setReturnValue(offer);
        }
    }
}
