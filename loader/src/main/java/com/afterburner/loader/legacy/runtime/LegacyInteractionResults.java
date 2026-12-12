package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.InteractionResult;

public final class LegacyInteractionResults {
    private static final int SUCCESS = 0;
    private static final int SUCCESS_NO_ITEM_USED = 1;
    private static final int CONSUME = 2;
    private static final int CONSUME_PARTIAL = 3;
    private static final int PASS = 4;
    private static final int FAIL = 5;

    private LegacyInteractionResults() {
    }

    public static InteractionResult[] values() {
        return new InteractionResult[] {
            InteractionResult.SUCCESS, successNoItemUsed(), InteractionResult.CONSUME, consumePartial(),
            InteractionResult.PASS, InteractionResult.FAIL
        };
    }

    public static int ordinal(final InteractionResult result) {
        if (result instanceof final InteractionResult.Success success) {
            if (success.shouldSwing()) {
                return success.wasItemInteraction() ? SUCCESS : SUCCESS_NO_ITEM_USED;
            }
            return success.wasItemInteraction() ? CONSUME : CONSUME_PARTIAL;
        }
        return result instanceof InteractionResult.Fail ? FAIL : PASS;
    }

    public static InteractionResult successNoItemUsed() {
        return InteractionResult.SUCCESS.withoutItem();
    }

    public static InteractionResult consumePartial() {
        return InteractionResult.CONSUME.withoutItem();
    }
}
