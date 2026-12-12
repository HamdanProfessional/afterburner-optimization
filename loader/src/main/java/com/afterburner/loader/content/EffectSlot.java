package com.afterburner.loader.content;

import com.afterburner.loader.api.content.EffectBehaviors;
import com.afterburner.loader.api.content.EffectSpec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;

public final class EffectSlot extends ContentSlot<EffectSpec, EffectBehaviors> {
    private MobEffect effect;

    public EffectSlot(final int index, final Identifier id) {
        super("effect", index, id);
    }

    @Override
    protected EffectSpec defaultSpec() {
        final EffectSpec spec = new EffectSpec();
        spec.name = "Unused Afterburner Effect";
        spec.category = "neutral";
        spec.color = 0x808080;
        return spec;
    }

    @Override
    protected EffectBehaviors defaultBehaviors() {
        return new EffectBehaviors();
    }

    public MobEffect effect() {
        return effect;
    }

    void setEffect(final MobEffect effect) {
        this.effect = effect;
    }
}
