package com.afterburner.loader.content;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class HotCalls {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Map<String, Integer> FAILURES = new ConcurrentHashMap<>();

    private HotCalls() {}

    public static void report(final Object content, final String hook, final Throwable error) {
        log("Hot content " + content, content + "#" + hook, hook, error);
    }

    public static void reportHook(final String modId, final String hook, final Throwable error) {
        log("Hot mod " + modId, modId + ":#" + hook, hook, error);
    }

    private static void log(final String source, final String key, final String hook, final Throwable error) {
        if (error instanceof VirtualMachineError vm) {
            throw vm;
        }
        final int count = FAILURES.merge(key, 1, Integer::sum);
        if (count == 1) {
            LOGGER.error("{} threw in {}; further errors from this hook are counted only", source, hook, error);
        } else if (count % 1000 == 0) {
            LOGGER.warn("{} has thrown {} times in {}", source, count, hook);
        }
    }

    public static void reset(final String ownerPrefix) {
        FAILURES.keySet().removeIf(key -> key.contains(ownerPrefix));
    }
}
