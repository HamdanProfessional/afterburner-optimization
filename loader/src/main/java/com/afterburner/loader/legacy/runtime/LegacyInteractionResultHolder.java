package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

public class LegacyInteractionResultHolder<T> {
    private final InteractionResult result;
    private final T object;

    public LegacyInteractionResultHolder(final InteractionResult result, final T object) {
        this.result = result;
        this.object = object;
    }

    public InteractionResult getResult() {
        return result;
    }

    public T getObject() {
        return object;
    }

    public static <T> LegacyInteractionResultHolder<T> success(final T object) {
        return new LegacyInteractionResultHolder<>(InteractionResult.SUCCESS, object);
    }

    public static <T> LegacyInteractionResultHolder<T> consume(final T object) {
        return new LegacyInteractionResultHolder<>(InteractionResult.CONSUME, object);
    }

    public static <T> LegacyInteractionResultHolder<T> pass(final T object) {
        return new LegacyInteractionResultHolder<>(InteractionResult.PASS, object);
    }

    public static <T> LegacyInteractionResultHolder<T> fail(final T object) {
        return new LegacyInteractionResultHolder<>(InteractionResult.FAIL, object);
    }

    public static <T> LegacyInteractionResultHolder<T> sidedSuccess(final T object, final boolean clientSide) {
        return new LegacyInteractionResultHolder<>(clientSide ? InteractionResult.SUCCESS : InteractionResult.CONSUME, object);
    }

    public static <T> LegacyInteractionResultHolder<T> of(final InteractionResult result, final T object) {
        return new LegacyInteractionResultHolder<>(result == null ? InteractionResult.PASS : result, object);
    }

    public static InteractionResult result(final LegacyInteractionResultHolder<?> holder) {
        return holder == null ? InteractionResult.PASS : holder.getResult();
    }

    @SuppressWarnings("unchecked")
    public static <T> LegacyInteractionResultHolder<T> of(final InteractionResult result) {
        return new LegacyInteractionResultHolder<>(result == null ? InteractionResult.PASS : result, (T) ItemStack.EMPTY);
    }
}
