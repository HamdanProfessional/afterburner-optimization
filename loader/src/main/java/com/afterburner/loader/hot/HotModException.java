package com.afterburner.loader.hot;

public class HotModException extends Exception {
    public HotModException(final String message) {
        super(message);
    }

    public HotModException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
