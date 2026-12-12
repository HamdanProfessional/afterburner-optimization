package com.afterburner.loader.legacy.runtime;

import java.lang.reflect.Method;

import com.mojang.logging.LogUtils;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import org.slf4j.Logger;

public final class LegacyCriterionListeners {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int ADD = 0;
    private static final int REMOVE = 1;
    private static final int CLEAR = 2;

    private static final ClassValue<Method[]> METHODS = new ClassValue<>() {
        @Override
        protected Method[] computeValue(final Class<?> type) {
            return new Method[] {
                find(type, "addPlayerListener", PlayerAdvancements.class, LegacyCriterionListener.class),
                find(type, "removePlayerListener", PlayerAdvancements.class, LegacyCriterionListener.class),
                find(type, "removePlayerListeners", PlayerAdvancements.class)
            };
        }
    };

    private LegacyCriterionListeners() {
    }

    private static Method find(final Class<?> type, final String name, final Class<?>... parameters) {
        try {
            final Method method = type.getMethod(name, parameters);
            try {
                method.setAccessible(true);
            } catch (final RuntimeException ignored) {
            }
            return method;
        } catch (final NoSuchMethodException | SecurityException e) {
            return null;
        }
    }

    private static void call(final CriterionTrigger<?> trigger, final int which, final Object... arguments) {
        if (trigger == null) {
            return;
        }
        final Method method = METHODS.get(trigger.getClass())[which];
        if (method == null) {
            return;
        }
        try {
            method.invoke(trigger, arguments);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("A 1.21 advancement trigger {} failed in {}", trigger.getClass().getName(), method.getName(), e);
        }
    }

    public static void add(final PlayerAdvancements advancements, final CriterionTrigger<?> trigger,
            final CriterionTriggerInstance instance, final AdvancementHolder advancement, final String criterion) {
        call(trigger, ADD, advancements, new LegacyCriterionListener<>(instance, advancement, criterion));
    }

    public static void remove(final PlayerAdvancements advancements, final CriterionTrigger<?> trigger,
            final CriterionTriggerInstance instance, final AdvancementHolder advancement, final String criterion) {
        call(trigger, REMOVE, advancements, new LegacyCriterionListener<>(instance, advancement, criterion));
    }

    public static void clear(final PlayerAdvancements advancements, final CriterionTrigger<?> trigger) {
        call(trigger, CLEAR, advancements);
    }
}
