package com.afterburner.loader.client;

import java.lang.ref.WeakReference;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import org.jspecify.annotations.Nullable;

public final class LastLogin {
    private static volatile @Nullable WeakReference<ClientPacketListener> listener;
    private static volatile @Nullable ClientboundLoginPacket packet;

    private LastLogin() {
    }

    public static void set(final ClientPacketListener listener, final ClientboundLoginPacket packet) {
        LastLogin.packet = packet;
        LastLogin.listener = new WeakReference<>(listener);
    }

    public static @Nullable ClientboundLoginPacket of(final ClientPacketListener current) {
        final WeakReference<ClientPacketListener> last = listener;
        return last != null && last.get() == current ? packet : null;
    }
}
