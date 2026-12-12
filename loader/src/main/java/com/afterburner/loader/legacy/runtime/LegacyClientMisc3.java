package com.afterburner.loader.legacy.runtime;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ViewportEvent;

public final class LegacyClientMisc3 {
    private LegacyClientMisc3() {
    }

    public static PlayerSkin getInsecureSkin(final SkinManager self, final GameProfile profile) {
        return self.createLookup(profile, false).get();
    }

    public static void enableStencil(final com.mojang.blaze3d.pipeline.RenderTarget self) {
    }

    public static com.mojang.blaze3d.platform.NativeImage readImage(final com.mojang.blaze3d.platform.NativeImage.Format format,
            final java.io.InputStream in) throws java.io.IOException {
        return com.mojang.blaze3d.platform.NativeImage.read(in);
    }

    public static double viewportPartialTick(final ViewportEvent self) {
        return self.getPartialTick();
    }

    public static double fov(final ViewportEvent.ComputeFov self) {
        return self.getFOV();
    }

    public static void setFov(final ViewportEvent.ComputeFov self, final double fov) {
        self.setFOV((float) fov);
    }

    public static net.minecraft.client.player.AbstractClientPlayer armPlayer(final RenderArmEvent self) {
        return net.minecraft.client.Minecraft.getInstance().player;
    }

    public static LegacyMultiBufferSource armBuffers(final RenderArmEvent self) {
        return recordInto(self.getNodeCollector());
    }

    public static LegacyMultiBufferSource handBuffers(final RenderHandEvent self) {
        return recordInto(self.getNodeCollector());
    }

    public static LivingEntity livingEventEntity(final RenderLivingEvent<?, ?, ?> self) {
        return source(self.getState()) instanceof final LivingEntity entity ? entity : null;
    }

    public static int livingEventLight(final RenderLivingEvent<?, ?, ?> self) {
        return self.getState().lightCoords;
    }

    public static float livingEventPartialTick(final RenderLivingEvent<?, ?, ?> self) {
        return partialTick(self.getState());
    }

    public static LegacyMultiBufferSource livingEventBuffers(final RenderLivingEvent<?, ?, ?> self) {
        return recordInto(self.getNodeCollector());
    }

    public static Entity nameTagEntity(final RenderNameTagEvent self) {
        return source(self.getState()) instanceof final Entity entity ? entity : null;
    }

    public static int nameTagLight(final RenderNameTagEvent self) {
        final EntityRenderState state = self.getState();
        return state.lightCoords;
    }

    public static float nameTagPartialTick(final RenderNameTagEvent self) {
        return partialTick(self.getState());
    }

    public static LegacyMultiBufferSource nameTagBuffers(final RenderNameTagEvent self) {
        return recordInto(self.getNodeCollector());
    }

    private static LegacyMultiBufferSource recordInto(final SubmitNodeCollector collector) {
        final LegacyRecordingBufferSource source = new LegacyRecordingBufferSource(collector);
        LegacyAfterListener.add(() -> source.submitTo(collector));
        return source;
    }

    private static Object source(final Object state) {
        return state instanceof final LegacyRenderStateAccess access ? access.afterburner$source() : null;
    }

    private static float partialTick(final Object state) {
        return state instanceof final LegacyRenderStateAccess access ? access.afterburner$partialTick()
                : net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }
}
