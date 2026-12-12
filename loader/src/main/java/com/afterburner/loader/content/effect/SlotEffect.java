package com.afterburner.loader.content.effect;

import com.afterburner.loader.api.content.EffectBehaviors;
import com.afterburner.loader.api.content.EffectSpec;
import com.afterburner.loader.content.EffectSlot;
import com.afterburner.loader.content.HotCalls;
import com.afterburner.loader.content.block.BlockLogic;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.function.BiConsumer;

public class SlotEffect extends MobEffect {
    private final EffectSlot slot;

    public SlotEffect(final EffectSlot slot) {
        super(MobEffectCategory.NEUTRAL, 0x808080);
        this.slot = slot;
    }

    @Override
    public Component getDisplayName() {
        final Identifier hot = slot.hotId();
        if (hot == null) {
            return Component.translatableWithFallback("effect.afterburner_loader.unused", "Unused Afterburner Effect");
        }
        final String fallback = slot.spec().name != null ? slot.spec().name : BlockLogic.titleCase(hot.getPath());
        return Component.translatableWithFallback("effect." + hot.getNamespace() + "." + hot.getPath(), fallback);
    }

    @Override
    public MobEffectCategory getCategory() {
        return switch (slot.spec().category == null ? "" : slot.spec().category.toLowerCase(Locale.ROOT)) {
            case "beneficial" -> MobEffectCategory.BENEFICIAL;
            case "harmful" -> MobEffectCategory.HARMFUL;
            default -> MobEffectCategory.NEUTRAL;
        };
    }

    @Override
    public boolean isBeneficial() {
        return getCategory() == MobEffectCategory.BENEFICIAL;
    }

    @Override
    public int getColor() {
        return slot.spec().color & 0xFFFFFF;
    }

    @Override
    public ParticleOptions createParticleOptions(final MobEffectInstance instance) {
        final int alpha = instance.isAmbient() ? 38 : 255;
        return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ARGB.color(alpha, getColor()));
    }

    @Override
    public boolean isInstantaneous() {
        return slot.spec().instant;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(final int tickCount, final int amplification) {
        if (slot.spec().instant) {
            return tickCount >= 1 && (slot.behaviors().onInstant != null || slot.behaviors().onTick != null);
        }
        if (slot.behaviors().onTick == null) {
            return false;
        }
        final int interval = Math.max(1, slot.spec().interval);
        return interval == 1 || tickCount % interval == 0;
    }

    @Override
    public boolean applyEffectTick(final ServerLevel serverLevel, final LivingEntity mob, final int amplification) {
        final EffectBehaviors.Instant instant = slot.behaviors().onInstant;
        if (slot.spec().instant && instant != null) {
            try {
                instant.apply(serverLevel, null, null, mob, amplification, 1.0);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onInstant", t);
            }
            return true;
        }
        final EffectBehaviors.Tick callback = slot.behaviors().onTick;
        if (callback == null) {
            return true;
        }
        try {
            return callback.tick(serverLevel, mob, amplification);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onTick", t);
            return true;
        }
    }

    @Override
    public void applyInstantaneousEffect(final ServerLevel level, final @Nullable Entity source, final @Nullable Entity owner,
                                         final LivingEntity mob, final int amplification, final double scale) {
        final EffectBehaviors.Instant callback = slot.behaviors().onInstant;
        if (callback == null) {
            applyEffectTick(level, mob, amplification);
            return;
        }
        try {
            callback.apply(level, source, owner, mob, amplification, scale);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onInstant", t);
        }
    }

    @Override
    public void onEffectStarted(final LivingEntity mob, final int amplifier) {
        final EffectBehaviors.Applied callback = slot.behaviors().onApplied;
        if (callback != null) {
            try {
                callback.applied(mob, amplifier);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onApplied", t);
            }
        }
    }

    @Override
    public void onMobHurt(final ServerLevel level, final LivingEntity mob, final int amplifier, final DamageSource source,
                          final float damage) {
        final EffectBehaviors.Hurt callback = slot.behaviors().onHurt;
        if (callback != null) {
            try {
                callback.hurt(level, mob, amplifier, source, damage);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onHurt", t);
            }
        }
    }

    private Identifier modifierId(final int index) {
        return Identifier.fromNamespaceAndPath("afterburner_loader", "effect/" + slot.id().getPath() + "/" + index);
    }

    private void forEachAttribute(final AttributeVisitor visitor) {
        final EffectSpec spec = slot.spec();
        for (int i = 0; i < spec.attributes.size(); i++) {
            final EffectSpec.AttributeEntry entry = spec.attributes.get(i);
            final Identifier id = entry.attribute == null ? null : Identifier.tryParse(entry.attribute);
            if (id == null) {
                continue;
            }
            final Optional<Holder.Reference<Attribute>> attribute = BuiltInRegistries.ATTRIBUTE.get(id);
            if (attribute.isPresent()) {
                visitor.visit(attribute.get(), modifierId(i), entry);
            }
        }
    }

    private static AttributeModifier.Operation operation(final String name) {
        return switch (name == null ? "" : name.toLowerCase(Locale.ROOT)) {
            case "add_multiplied_base", "multiply_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case "add_multiplied_total", "multiply_total", "multiply" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> AttributeModifier.Operation.ADD_VALUE;
        };
    }

    @Override
    public void createModifiers(final int amplifier, final BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        forEachAttribute((attribute, id, entry) -> consumer.accept(attribute,
                new AttributeModifier(id, entry.amount * (amplifier + 1), operation(entry.operation))));
    }

    @Override
    public void removeAttributeModifiers(final AttributeMap attributes) {
        final int count = Math.max(8, slot.spec().attributes.size());
        for (final Holder<Attribute> attribute : BuiltInRegistries.ATTRIBUTE.asHolderIdMap()) {
            final AttributeInstance instance = attributes.getInstance(attribute);
            if (instance != null) {
                for (int i = 0; i < count; i++) {
                    instance.removeModifier(modifierId(i));
                }
            }
        }
    }

    @Override
    public void addAttributeModifiers(final AttributeMap attributes, final int amplifier) {
        forEachAttribute((attribute, id, entry) -> {
            final AttributeInstance instance = attributes.getInstance(attribute);
            if (instance != null) {
                instance.removeModifier(id);
                instance.addPermanentModifier(new AttributeModifier(id, entry.amount * (amplifier + 1),
                        operation(entry.operation)));
            }
        });
    }

    @FunctionalInterface
    private interface AttributeVisitor {
        void visit(Holder<Attribute> attribute, Identifier id, EffectSpec.AttributeEntry entry);
    }
}
