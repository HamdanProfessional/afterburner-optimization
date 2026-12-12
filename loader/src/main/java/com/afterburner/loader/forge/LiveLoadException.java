package com.afterburner.loader.forge;

public class LiveLoadException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public LiveLoadException(final String message) {
        super(message);
    }

    public LiveLoadException(final String message, final Throwable cause) {
        super(message, cause);
    }

    public static final class AlreadyLoaded extends LiveLoadException {
        private static final long serialVersionUID = 1L;

        public AlreadyLoaded(final String modIds) {
            super(modIds + " is already loaded");
        }
    }

    public static final class NeedsRestart extends LiveLoadException {
        private static final long serialVersionUID = 1L;

        public NeedsRestart(final String message) {
            super(message);
        }
    }

    public static final class Incompatible extends LiveLoadException {
        private static final long serialVersionUID = 1L;

        public Incompatible(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    public static final class MissingDependency extends LiveLoadException {
        private static final long serialVersionUID = 1L;

        private final String modId;

        public MissingDependency(final String message, final String modId) {
            super(message);
            this.modId = modId;
        }

        public String modId() {
            return modId;
        }
    }
}
