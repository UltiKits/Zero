package com.ultikits.zero.kernel.runtime.internal;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.Scheduled;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Finds {@link Scheduled} methods on managed instances, validates them and registers one task per
 * method. Each task is recorded in the ledger so it is cancelled when the instance closes.
 */
public final class ScheduledTasks {

    private static final String PREFIX = "[UltiKits Zero] ";

    private ScheduledTasks() {}

    public static int register(
            List<Object> instances,
            RuntimeBackend backend,
            RegistrationLedger ledger,
            Logger logger) {
        int count = 0;
        for (Object instance : instances) {
            for (Class<?> current = instance.getClass();
                    current != null && current != Object.class;
                    current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    Scheduled scheduled = method.getAnnotation(Scheduled.class);
                    if (scheduled == null) {
                        continue;
                    }
                    String location = Reflection.describe(method);
                    if (method.getParameterCount() != 0
                            || Modifier.isStatic(method.getModifiers())) {
                        throw new ZeroException(
                                ErrorCode.CONTAINER_INVALID_COMPONENT,
                                "@Scheduled method must be a no-argument instance method: "
                                        + location);
                    }
                    if (scheduled.period() <= 0) {
                        throw new ZeroException(
                                ErrorCode.CONTAINER_INVALID_COMPONENT,
                                "@Scheduled period must be positive: " + location);
                    }
                    Reflection.makeAccessible(method);
                    TaskHandle handle =
                            backend.schedule(
                                    scheduled.delay(),
                                    scheduled.period(),
                                    scheduled.async(),
                                    () -> invoke(method, instance, logger));
                    ledger.add("scheduled " + location, handle::cancel);
                    count++;
                }
            }
        }
        return count;
    }

    private static void invoke(Method method, Object instance, Logger logger) {
        try {
            Reflection.invoke(method, instance, new Object[0]);
        } catch (ReflectiveOperationException failure) {
            logger.log(
                    Level.WARNING,
                    PREFIX + "scheduled method failed: " + Reflection.describe(method),
                    failure);
        }
    }
}
