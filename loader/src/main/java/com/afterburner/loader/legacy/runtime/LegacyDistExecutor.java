package com.afterburner.loader.legacy.runtime;

import java.io.Serializable;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;

public final class LegacyDistExecutor {
    private LegacyDistExecutor() {
    }

    private static boolean on(final Dist dist) {
        return FMLEnvironment.dist == dist;
    }

    public static <T> T callWhenOn(final Dist dist, final Supplier<Callable<T>> toRun) {
        return unsafeCallWhenOn(dist, toRun);
    }

    public static <T> T unsafeCallWhenOn(final Dist dist, final Supplier<Callable<T>> toRun) {
        if (!on(dist)) {
            return null;
        }
        try {
            return toRun.get().call();
        } catch (final RuntimeException e) {
            throw e;
        } catch (final Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> T safeCallWhenOn(final Dist dist, final Supplier<SafeCallable<T>> toRun) {
        if (!on(dist)) {
            return null;
        }
        try {
            return toRun.get().call();
        } catch (final RuntimeException e) {
            throw e;
        } catch (final Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void runWhenOn(final Dist dist, final Supplier<Runnable> toRun) {
        unsafeRunWhenOn(dist, toRun);
    }

    public static void unsafeRunWhenOn(final Dist dist, final Supplier<Runnable> toRun) {
        if (on(dist)) {
            toRun.get().run();
        }
    }

    public static void safeRunWhenOn(final Dist dist, final Supplier<SafeRunnable> toRun) {
        if (on(dist)) {
            toRun.get().run();
        }
    }

    public static <T> T runForDist(final Supplier<Supplier<T>> clientTarget, final Supplier<Supplier<T>> serverTarget) {
        return unsafeRunForDist(clientTarget, serverTarget);
    }

    public static <T> T unsafeRunForDist(final Supplier<Supplier<T>> clientTarget, final Supplier<Supplier<T>> serverTarget) {
        return (on(Dist.CLIENT) ? clientTarget : serverTarget).get().get();
    }

    public static <T> T safeRunForDist(final Supplier<SafeSupplier<T>> clientTarget, final Supplier<SafeSupplier<T>> serverTarget) {
        return (on(Dist.CLIENT) ? clientTarget : serverTarget).get().get();
    }

    public interface SafeReferent {
    }

    public interface SafeRunnable extends SafeReferent, Runnable, Serializable {
    }

    public interface SafeSupplier<T> extends SafeReferent, Supplier<T>, Serializable {
    }

    public interface SafeCallable<T> extends SafeReferent, Callable<T>, Serializable {
    }
}
