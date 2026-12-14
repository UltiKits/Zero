package com.ultikits.zero.kernel.runtime.internal;

import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Diagnostic;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.Name;
import com.ultikits.zero.kernel.runtime.PostConstruct;
import com.ultikits.zero.kernel.runtime.PreDestroy;
import com.ultikits.zero.kernel.runtime.Priority;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Constructor-first dependency injection for discovered components and externally created objects
 * such as command classes. The container owns the created instances and closes them in reverse
 * creation order.
 */
public final class Container {

    private final Diagnostics diagnostics;
    private final Map<Class<?>, BeanDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, BeanDefinition> namedBeans = new LinkedHashMap<>();
    private final List<ExternalBean> externalBeans = new ArrayList<>();
    private final List<Object> ownedInstances = new ArrayList<>();
    private final Deque<Class<?>> resolutionStack = new ArrayDeque<>();
    private boolean closed;

    public Container(List<Class<?>> componentClasses, Diagnostics diagnostics) {
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
        for (Class<?> type : componentClasses) {
            registerDefinition(type);
        }
    }

    /** Registers an object owned by the composition root, such as the plugin or a platform port. */
    public void registerSingleton(Class<?> type, Object instance) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(instance, "instance");
        if (!type.isInstance(instance)) {
            throw new IllegalArgumentException(
                    type.getName() + " is not compatible with " + instance);
        }
        externalBeans.add(new ExternalBean(type, () -> instance));
    }

    /**
     * Registers a supplier for an object owned by the composition root. The supplier is evaluated
     * at most once, on the first injection point that requests {@code type}; a service the plugin
     * never asks for is never created. The supplier must return a non-null instance assignable to
     * {@code type}.
     *
     * <p>Resolution is single-threaded by contract: the composition root resolves on the global
     * thread. The supplier may throw; the failure is reported at the injection point.
     *
     * @param type the declared type used to match injection points
     * @param supplier the factory, called at most once on first resolution
     */
    public void registerSupplier(Class<?> type, Supplier<?> supplier) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(supplier, "supplier");
        externalBeans.add(new ExternalBean(type, supplier));
    }

    public void instantiateComponents() {
        ensureOpen();
        for (BeanDefinition definition : List.copyOf(definitions.values())) {
            resolveDefinition(definition, definition.type.getSimpleName());
        }
    }

    public <T> T get(Class<T> type) {
        ensureOpen();
        Objects.requireNonNull(type, "type");
        return type.cast(resolve(type, null, null, "lookup of " + type.getName(), true));
    }

    /** Creates and injects an object that is not a component, such as a command class. */
    public <T> T create(Class<T> type) {
        ensureOpen();
        Objects.requireNonNull(type, "type");
        BeanDefinition definition = definitions.get(type);
        if (definition != null) {
            return type.cast(resolveDefinition(definition, type.getSimpleName()));
        }
        Object instance = construct(type, type.getName());
        ownedInstances.add(instance);
        injectMembers(instance, type);
        invokePostConstruct(instance, type);
        return type.cast(instance);
    }

    public List<Object> managedInstances() {
        return List.copyOf(ownedInstances);
    }

    public int componentCount() {
        return definitions.size();
    }

    /**
     * Closes owned instances in reverse creation order. Idempotent; failures are returned rather
     * than thrown so the runtime can report all of them.
     */
    public List<Failure> close() {
        if (closed) {
            return List.of();
        }
        closed = true;
        List<Failure> failures = new ArrayList<>();
        List<Object> closing = new ArrayList<>(ownedInstances);
        Collections.reverse(closing);
        for (Object instance : closing) {
            invokePreDestroy(instance, failures);
        }
        ownedInstances.clear();
        definitions.clear();
        namedBeans.clear();
        externalBeans.clear();
        return List.copyOf(failures);
    }

    private void registerDefinition(Class<?> type) {
        String name = beanName(type);
        BeanDefinition definition = new BeanDefinition(type, name, priority(type));
        definitions.put(type, definition);
        if (namedBeans.containsKey(name)) {
            throw fail(
                    ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION,
                    type.getName(),
                    "duplicate bean name '" + name + "'");
        }
        namedBeans.put(name, definition);
        namedBeans.putIfAbsent(type.getName(), definition);
    }

    private Object resolveDefinition(BeanDefinition definition, String location) {
        if (resolutionStack.contains(definition.type)) {
            String cycle =
                    resolutionStack.stream()
                            .map(Class::getSimpleName)
                            .collect(Collectors.joining(" -> "));
            throw fail(
                    ErrorCode.CONTAINER_CIRCULAR_DEPENDENCY,
                    location,
                    "circular dependency: " + cycle + " -> " + definition.type.getSimpleName());
        }
        if (definition.instance != null) {
            return definition.instance;
        }
        resolutionStack.push(definition.type);
        try {
            Object instance = construct(definition.type, definition.name);
            definition.instance = instance;
            ownedInstances.add(instance);
            injectMembers(instance, definition.type);
            invokePostConstruct(instance, definition.type);
            return instance;
        } finally {
            resolutionStack.pop();
        }
    }

    private Object construct(Class<?> type, String location) {
        Constructor<?> constructor = selectConstructor(type, location);
        Reflection.makeAccessible(constructor);
        Parameter[] parameters = constructor.getParameters();
        Object[] arguments = new Object[parameters.length];
        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            arguments[index] =
                    resolve(
                            parameter.getType(),
                            parameter,
                            nameOf(parameter),
                            "parameter " + index + " of " + Reflection.describe(constructor),
                            true);
        }
        try {
            return Reflection.construct(constructor, arguments);
        } catch (ReflectiveOperationException failure) {
            throw fail(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    location,
                    "constructor failed: " + Reflection.causeSummary(failure));
        }
    }

    private Constructor<?> selectConstructor(Class<?> type, String location) {
        Constructor<?>[] constructors = type.getDeclaredConstructors();
        List<Constructor<?>> annotated =
                Arrays.stream(constructors)
                        .filter(constructor -> constructor.isAnnotationPresent(Autowired.class))
                        .toList();
        Constructor<?> selected;
        if (annotated.size() > 1) {
            throw fail(
                    ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION,
                    location,
                    "more than one constructor is annotated with @Autowired");
        } else if (annotated.size() == 1) {
            selected = annotated.get(0);
        } else if (constructors.length == 1) {
            selected = constructors[0];
        } else {
            selected =
                    Arrays.stream(constructors)
                            .filter(constructor -> constructor.getParameterCount() == 0)
                            .findFirst()
                            .orElseThrow(
                                    () ->
                                            fail(
                                                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                                                    location,
                                                    "several constructors and none is annotated with @Autowired"));
        }
        if (Modifier.isPrivate(selected.getModifiers())) {
            throw fail(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    location,
                    "the selected constructor is private");
        }
        return selected;
    }

    private void injectMembers(Object instance, Class<?> type) {
        for (Class<?> current : hierarchy(type)) {
            for (Field field : current.getDeclaredFields()) {
                if (!field.isAnnotationPresent(Autowired.class)) {
                    continue;
                }
                if (Modifier.isStatic(field.getModifiers())
                        || Modifier.isFinal(field.getModifiers())) {
                    throw fail(
                            ErrorCode.CONTAINER_INVALID_COMPONENT,
                            fieldLocation(field),
                            "@Autowired fields must be non-static and non-final");
                }
                boolean required = field.getAnnotation(Autowired.class).required();
                Object value =
                        resolve(
                                field.getType(),
                                field,
                                nameOf(field),
                                fieldLocation(field),
                                required);
                if (value == null) {
                    continue;
                }
                Reflection.makeAccessible(field);
                try {
                    Reflection.setField(field, instance, value);
                } catch (ReflectiveOperationException failure) {
                    throw fail(
                            ErrorCode.CONTAINER_INVALID_COMPONENT,
                            fieldLocation(field),
                            "field injection failed: " + Reflection.causeSummary(failure));
                }
            }
        }
        for (Class<?> current : hierarchy(type)) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.isAnnotationPresent(Autowired.class)) {
                    continue;
                }
                if (Modifier.isStatic(method.getModifiers())) {
                    throw fail(
                            ErrorCode.CONTAINER_INVALID_COMPONENT,
                            Reflection.describe(method),
                            "@Autowired methods must not be static");
                }
                invokeInjectedMethod(instance, method);
            }
        }
    }

    private void invokeInjectedMethod(Object instance, Method method) {
        Parameter[] parameters = method.getParameters();
        Object[] arguments = new Object[parameters.length];
        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            arguments[index] =
                    resolve(
                            parameter.getType(),
                            parameter,
                            nameOf(parameter),
                            "parameter " + index + " of " + Reflection.describe(method),
                            true);
        }
        Reflection.makeAccessible(method);
        try {
            Reflection.invoke(method, instance, arguments);
        } catch (ReflectiveOperationException failure) {
            throw fail(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    Reflection.describe(method),
                    "method injection failed: " + Reflection.causeSummary(failure));
        }
    }

    private void invokePostConstruct(Object instance, Class<?> type) {
        for (Class<?> current : hierarchy(type)) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.isAnnotationPresent(PostConstruct.class)) {
                    continue;
                }
                if (method.getParameterCount() != 0 || Modifier.isStatic(method.getModifiers())) {
                    throw fail(
                            ErrorCode.CONTAINER_INVALID_COMPONENT,
                            Reflection.describe(method),
                            "@PostConstruct must be a no-argument instance method");
                }
                Reflection.makeAccessible(method);
                try {
                    Reflection.invoke(method, instance, new Object[0]);
                } catch (ReflectiveOperationException failure) {
                    throw fail(
                            ErrorCode.CONTAINER_INVALID_COMPONENT,
                            Reflection.describe(method),
                            "@PostConstruct failed: " + Reflection.causeSummary(failure));
                }
            }
        }
    }

    private void invokePreDestroy(Object instance, List<Failure> failures) {
        List<Class<?>> hierarchy = new ArrayList<>(hierarchy(instance.getClass()));
        Collections.reverse(hierarchy);
        for (Class<?> current : hierarchy) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.isAnnotationPresent(PreDestroy.class)) {
                    continue;
                }
                if (method.getParameterCount() != 0 || Modifier.isStatic(method.getModifiers())) {
                    failures.add(
                            new Failure(
                                    Reflection.describe(method),
                                    new IllegalStateException(
                                            "@PreDestroy must be a no-argument instance method")));
                    continue;
                }
                Reflection.makeAccessible(method);
                try {
                    Reflection.invoke(method, instance, new Object[0]);
                } catch (ReflectiveOperationException failure) {
                    failures.add(new Failure(Reflection.describe(method), failure));
                }
            }
        }
    }

    private Object resolve(
            Class<?> requested,
            AnnotatedElement injectionPoint,
            String requestedName,
            String location,
            boolean required) {
        if (requested.isPrimitive()) {
            throw fail(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    location,
                    "primitive types cannot be injected");
        }
        if (requestedName != null) {
            BeanDefinition definition = namedBeans.get(requestedName);
            if (definition == null) {
                throw fail(
                        ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION,
                        location,
                        "no bean named '" + requestedName + "'");
            }
            return resolveDefinition(definition, location);
        }

        List<BeanDefinition> candidates =
                definitions.values().stream()
                        .filter(definition -> requested.isAssignableFrom(definition.type))
                        .toList();
        List<ExternalBean> externalCandidates =
                externalBeans.stream()
                        .filter(
                                bean ->
                                        requested.isAssignableFrom(bean.type)
                                                || (bean.resolved
                                                        && requested.isInstance(bean.instance)))
                        .toList();

        if (candidates.isEmpty() && externalCandidates.isEmpty()) {
            if (required) {
                throw fail(
                        ErrorCode.CONTAINER_INVALID_COMPONENT,
                        location,
                        "no bean of type " + requested.getName());
            }
            return null;
        }
        if (!candidates.isEmpty() && !externalCandidates.isEmpty()) {
            throw fail(
                    ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION,
                    location,
                    "both a component and a registered external bean match " + requested.getName());
        }
        if (externalCandidates.size() > 1) {
            throw fail(
                    ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION,
                    location,
                    "several registered external beans match " + requested.getName());
        }
        if (!externalCandidates.isEmpty()) {
            return resolveExternal(externalCandidates.get(0), location);
        }
        if (candidates.size() == 1) {
            return resolveDefinition(candidates.get(0), location);
        }
        int highest = candidates.stream().mapToInt(BeanDefinition::priority).max().orElse(0);
        List<BeanDefinition> best =
                candidates.stream().filter(definition -> definition.priority == highest).toList();
        if (best.size() > 1) {
            String names =
                    best.stream()
                            .map(definition -> definition.type.getName())
                            .collect(Collectors.joining(", "));
            throw fail(
                    ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION,
                    location,
                    "several beans match "
                            + requested.getName()
                            + ": "
                            + names
                            + "; add @Name or @Priority");
        }
        return resolveDefinition(best.get(0), location);
    }

    private Object resolveExternal(ExternalBean bean, String location) {
        if (bean.resolved) {
            return bean.instance;
        }
        Object value = bean.supplier.get();
        if (value == null) {
            throw fail(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    location,
                    "the registered supplier for " + bean.type.getName() + " returned null");
        }
        if (!bean.type.isInstance(value)) {
            throw fail(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    location,
                    "the registered supplier for "
                            + bean.type.getName()
                            + " returned "
                            + value.getClass().getName());
        }
        bean.instance = value;
        bean.resolved = true;
        return value;
    }

    private static String beanName(Class<?> type) {
        Name name = type.getAnnotation(Name.class);
        if (name == null) {
            return type.getName();
        }
        String value = name.value().trim();
        if (value.isEmpty()) {
            throw new ZeroException(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    "@Name on " + type.getName() + " is empty");
        }
        return value;
    }

    private static int priority(Class<?> type) {
        Priority priority = type.getAnnotation(Priority.class);
        return priority == null ? 0 : priority.value();
    }

    private static String nameOf(AnnotatedElement element) {
        Name name = element.getAnnotation(Name.class);
        return name == null || name.value().isBlank() ? null : name.value().trim();
    }

    private static List<Class<?>> hierarchy(Class<?> type) {
        Deque<Class<?>> classes = new ArrayDeque<>();
        for (Class<?> current = type;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            classes.push(current);
        }
        return List.copyOf(classes);
    }

    private static String fieldLocation(Field field) {
        return field.getDeclaringClass().getName() + "#" + field.getName();
    }

    private void ensureOpen() {
        if (closed) {
            throw new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "the container is closed");
        }
    }

    private ZeroException fail(ErrorCode code, String location, String message) {
        Diagnostic diagnostic = new Diagnostic(code, location, message);
        diagnostics.add(diagnostic);
        return new ZeroException(List.of(diagnostic));
    }

    private static final class BeanDefinition {

        private final Class<?> type;
        private final String name;
        private final int priority;
        private Object instance;

        private BeanDefinition(Class<?> type, String name, int priority) {
            this.type = type;
            this.name = name;
            this.priority = priority;
        }

        private int priority() {
            return priority;
        }
    }

    private static final class ExternalBean {

        private final Class<?> type;
        private final Supplier<?> supplier;
        private Object instance;
        private boolean resolved;

        private ExternalBean(Class<?> type, Supplier<?> supplier) {
            this.type = type;
            this.supplier = supplier;
        }
    }

    /** A cleanup failure that did not prevent the remaining components from closing. */
    public record Failure(String location, Throwable cause) {}
}
