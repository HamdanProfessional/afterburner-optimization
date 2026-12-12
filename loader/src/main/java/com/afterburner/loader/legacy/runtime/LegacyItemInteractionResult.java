package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.InteractionResult;

public enum LegacyItemInteractionResult {
    SUCCESS(InteractionResult.SUCCESS),
    CONSUME(InteractionResult.CONSUME),
    CONSUME_PARTIAL(InteractionResult.CONSUME),
    PASS_TO_DEFAULT_BLOCK_INTERACTION(InteractionResult.PASS),
    SKIP_DEFAULT_BLOCK_INTERACTION(InteractionResult.PASS),
    FAIL(InteractionResult.FAIL);

    private final InteractionResult result;

    LegacyItemInteractionResult(final InteractionResult result) {
        this.result = result;
    }

    public InteractionResult result() {
        return result;
    }

    public boolean consumesAction() {
        return result.consumesAction();
    }

    public static LegacyItemInteractionResult sidedSuccess(final boolean clientSide) {
        return clientSide ? SUCCESS : CONSUME;
    }

    public static LegacyItemInteractionResult of(final InteractionResult result) {
        if (result == null) {
            return PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (result == InteractionResult.SUCCESS || result == InteractionResult.SUCCESS_SERVER) {
            return SUCCESS;
        }
        if (result == InteractionResult.CONSUME) {
            return CONSUME;
        }
        if (result == InteractionResult.FAIL) {
            return FAIL;
        }
        return PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
