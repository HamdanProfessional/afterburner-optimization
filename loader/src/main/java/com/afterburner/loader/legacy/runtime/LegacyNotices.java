package com.afterburner.loader.legacy.runtime;

import java.util.function.Consumer;

public final class LegacyNotices {
    private static volatile Consumer<String> chat;

    private LegacyNotices() {
    }

    public static void chat(final Consumer<String> sink) {
        chat = sink;
    }

    static void turnedOff(final String modId, final String event, final String what, final String reason) {
        final String head = head(modId, what);
        LegacyEvents.LOGGER.warn("{}: the {} listener ({}) uses something 26.3 lacks ({}); it was turned off", head, event, what, reason);
        tell(head + ": " + article(event) + event + " listener uses something 26.3 lacks (" + reason + "); it was turned off");
    }

    static void task(final String modId, final String what, final String reason) {
        final String head = modId == null || modId.isEmpty() ? "1.21 mod task " + what : "1.21 mod " + modId;
        LegacyEvents.LOGGER.warn("{}: a task it queued ({}) uses something 26.3 lacks ({}); it was skipped", head, what, reason);
        tell(head + ": a task it queued uses something 26.3 lacks (" + reason + "); it was skipped");
    }

    static void reloadListener(final String what, final String reason) {
        LegacyEvents.LOGGER.warn("1.21 reload listener {} uses something 26.3 lacks ({}); it was skipped", what, reason);
        tell("1.21 reload listener " + what + " uses something 26.3 lacks (" + reason + "); it was skipped");
    }

    static void mixinHandler(final String modId, final String what, final String reason) {
        final String head = modId == null || modId.isEmpty() ? "1.21 mod mixin handler " + what : "1.21 mod " + modId;
        LegacyEvents.LOGGER.warn("{}: mixin handler {} uses something 26.3 lacks ({}); it was turned off", head, what, reason);
        tell(head + ": mixin handler " + what + " uses something 26.3 lacks (" + reason + "); it was turned off");
    }

    static void leftOut(final String modId, final String event, final String what, final String reason) {
        final String head = head(modId, what);
        final String gone = event.startsWith("a removed ") ? event : event + ", which 26.3 doesn't have";
        LegacyEvents.LOGGER.warn("{}: a listener ({}) listens to {}; it was left out ({})", head, what, gone, reason);
        tell(head + ": a listener listens to " + gone + "; that listener was left out");
    }

    static void leftOutClass(final String modId, final String className, final String reason) {
        final String head = modId == null || modId.isEmpty() ? "1.21 mod listener " + className : "1.21 mod " + modId;
        LegacyEvents.LOGGER.warn("{}: couldn't register the listeners of {}: {}", head, className, reason);
        tell(head + ": couldn't register the listeners of " + className + " (" + reason + "); they were left out");
    }

    private static String head(final String modId, final String what) {
        return modId == null || modId.isEmpty() ? "1.21 mod listener " + what : "1.21 mod " + modId;
    }

    private static String article(final String word) {
        return word.isEmpty() || "AEIOUaeiou".indexOf(word.charAt(0)) < 0 ? "a " : "an ";
    }

    static String reason(final Throwable error) {
        Throwable source = error;
        if (source instanceof ExceptionInInitializerError && source.getCause() != null) {
            source = source.getCause();
        }
        final String message = source.getMessage();
        return message == null || message.isBlank() ? source.toString() : message;
    }

    static String simpleName(final String className) {
        final int dot = className.lastIndexOf('.');
        final String simple = dot < 0 ? className : className.substring(dot + 1);
        final int dollar = simple.lastIndexOf('$');
        return dollar < 0 ? simple : simple.substring(dollar + 1);
    }

    private static void tell(final String message) {
        final Consumer<String> sink = chat;
        if (sink == null) {
            return;
        }
        try {
            sink.accept(message);
        } catch (final RuntimeException | LinkageError e) {
            LegacyEvents.LOGGER.debug("Could not show the legacy mod notice '{}': {}", message, e.toString());
        }
    }
}
