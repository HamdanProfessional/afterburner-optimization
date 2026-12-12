package com.afterburner;

import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;

public final class MethodNames {
	private MethodNames() {
	}

	public interface Of0<T> extends Serializable {
		boolean test(T self);
	}

	public interface Of1<T, A> extends Serializable {
		boolean test(T self, A a);
	}

	public interface Of2<T, A, B> extends Serializable {
		boolean test(T self, A a, B b);
	}

	public static String of(Serializable reference) {
		try {
			Method write = reference.getClass().getDeclaredMethod("writeReplace");
			write.setAccessible(true);
			return ((SerializedLambda) write.invoke(reference)).getImplMethodName();
		} catch (ReflectiveOperationException | RuntimeException e) {
			throw new IllegalStateException("Cannot read a method name from a method reference", e);
		}
	}
}
