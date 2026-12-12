package com.afterburner.loader.legacy.runtime;

public class LegacyTuple<A, B> {
    private A a;
    private B b;

    public LegacyTuple(final A a, final B b) {
        this.a = a;
        this.b = b;
    }

    public A getA() {
        return a;
    }

    public void setA(final A a) {
        this.a = a;
    }

    public B getB() {
        return b;
    }

    public void setB(final B b) {
        this.b = b;
    }
}
