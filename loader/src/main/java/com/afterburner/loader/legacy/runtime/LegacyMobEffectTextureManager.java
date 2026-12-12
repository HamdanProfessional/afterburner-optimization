package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.effect.MobEffect;

public final class LegacyMobEffectTextureManager {
    static final LegacyMobEffectTextureManager INSTANCE = new LegacyMobEffectTextureManager();

    private LegacyMobEffectTextureManager() {
    }

    public TextureAtlasSprite get(final Holder<MobEffect> effect) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.GUI).getSprite(Hud.getMobEffectSprite(effect));
    }
}
