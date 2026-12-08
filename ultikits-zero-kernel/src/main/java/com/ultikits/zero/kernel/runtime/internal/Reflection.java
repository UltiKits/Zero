package com.ultikits.zero.kernel.runtime.internal;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Reflection helpers confined to the container; they never reach JDK internals or server code. */
final class Reflection {

    private Reflection() {}

    static void makeAccessible(AccessibleObject member) {
        member.setAccessible(true);
    }

    static Object construct(Constructor<?> constructor, Object[] arguments)
            throws ReflectiveOperationException {
        try {
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException exception) {
            throw new ReflectiveOperationException(
                    "constructor threw", exception.getTargetException());
        }
    }

    static Object invoke(Method method, Object target, Object[] arguments)
            throws ReflectiveOperationException {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException exception) {
            throw new ReflectiveOperationException("method threw", exception.getTargetException());
        }
    }

    static void setField(Field field, Object target, Object value)
            throws ReflectiveOperationException {
        try {
            field.set(target, value);
        } catch (IllegalAccessException exception) {
            throw new ReflectiveOperationException("cannot write field", exception);
        }
    }

    static String describe(Class<?> type) {
        return type.getName();
    }

    static String describe(Method method) {
        return method.getDeclaringClass().getName() + "#" + method.getName();
    }

    static String describe(Constructor<?> constructor) {
        return constructor.getDeclaringClass().getName() + "#<init>";
    }

    static String causeSummary(Throwable throwable) {
        Throwable cause = throwable;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return cause.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message);
    }
}
