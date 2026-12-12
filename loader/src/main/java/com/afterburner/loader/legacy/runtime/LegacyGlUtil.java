package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;

import net.minecraft.client.gui.components.debug.DebugEntrySystemSpecs;

public final class LegacyGlUtil {
    private LegacyGlUtil() {
    }

    public static String getVendor() {
        final DeviceInfo info = info();
        return info == null ? "" : info.vendorName();
    }

    public static String getRenderer() {
        final DeviceInfo info = info();
        return info == null ? "" : info.name();
    }

    public static String getOpenGLVersion() {
        final DeviceInfo info = info();
        return info == null ? "" : info.driverInfo();
    }

    public static String getCpuInfo() {
        return DebugEntrySystemSpecs.getCpuInfo();
    }

    private static DeviceInfo info() {
        try {
            return RenderSystem.getDevice().getDeviceInfo();
        } catch (final RuntimeException e) {
            return null;
        }
    }
}
