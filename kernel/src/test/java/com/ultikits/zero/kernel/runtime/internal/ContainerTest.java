package com.ultikits.zero.kernel.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.Name;
import com.ultikits.zero.kernel.runtime.PostConstruct;
import com.ultikits.zero.kernel.runtime.PreDestroy;
import com.ultikits.zero.kernel.runtime.Priority;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ContainerTest {

    @Test
    void constructorInjectionCreatesDependenciesFirst() {
        Container container = container(Consumer.class, Dependency.class);
        container.instantiateComponents();

        assertThat(container.get(Consumer.class).dependency).isNotNull();
        assertThat(container.managedInstances()).hasSize(2);
        assertThat(container.close()).isEmpty();
    }

    @Test
    void fieldAndMethodInjectionWork() {
        Container container =
                container(FieldConsumer.class, MethodConsumer.class, Dependency.class);
        container.instantiateComponents();

        assertThat(container.get(FieldConsumer.class).dependency()).isNotNull();
        assertThat(container.get(MethodConsumer.class).dependency).isNotNull();
        container.close();
    }

    @Test
    void postConstructAndPreDestroyRunInOrder() {
        EventLog log = new EventLog();
        Container container = container(First.class, Second.class);
        container.registerSingleton(EventLog.class, log);
        container.instantiateComponents();
        container.close();

        assertThat(log.events)
                .containsExactly(
                        "first", "init-first", "second", "destroy-second", "destroy-first");
    }

    @Test
    void circularDependenciesAreRejected() {
        Container container = container(CycleA.class, CycleB.class);
        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_CIRCULAR_DEPENDENCY));
    }

    @Test
    void equalPrioritiesAreAmbiguous() {
        Container container = container(FirstImpl.class, SecondImpl.class, AmbiguousConsumer.class);
        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_AMBIGUOUS_IMPLEMENTATION));
    }

    @Test
    void highestPriorityWins() {
        Container container = container(HighImpl.class, LowImpl.class, PriorityConsumer.class);
        container.instantiateComponents();

        assertThat(container.get(PriorityConsumer.class).contract).isInstanceOf(HighImpl.class);
        container.close();
    }

    @Test
    void namedBeansAreSelectedByParameterName() {
        Container container = container(LeftImpl.class, RightImpl.class, NamedConsumer.class);
        container.instantiateComponents();

        assertThat(container.get(NamedConsumer.class).contract).isInstanceOf(LeftImpl.class);
        container.close();
    }

    @Test
    void missingDependencyIsAValidationFailure() {
        Container container = container(MissingConsumer.class);
        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }

    @Test
    void optionalFieldsMayStayNull() {
        Container container = container(OptionalConsumer.class);
        container.instantiateComponents();

        assertThat(container.get(OptionalConsumer.class).missing).isNull();
        container.close();
    }

    @Test
    void privateConstructorsAreRejected() {
        Container container = container(PrivateConstructor.class);
        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }

    @Test
    void staticInjectionIsRejected() {
        Container container = container(StaticField.class);
        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }

    @Test
    void externalObjectsAreInjectedAndClosed() {
        Container container = container(Dependency.class);
        container.instantiateComponents();
        External external = container.create(External.class);

        assertThat(external.dependency).isNotNull();
        container.close();
        assertThatThrownBy(() -> container.get(Dependency.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    @Test
    void closeIsIdempotent() {
        Container container = container(Dependency.class);
        container.instantiateComponents();
        assertThat(container.close()).isEmpty();
        assertThat(container.close()).isEmpty();
    }

    @Test
    void externalSuppliersAreCreatedOnFirstResolutionOnly() {
        EventLog log = new EventLog();
        AtomicInteger calls = new AtomicInteger();
        Container container = container(SupplierConsumer.class);
        container.registerSupplier(
                EventLog.class,
                () -> {
                    calls.incrementAndGet();
                    return log;
                });

        assertThat(calls).hasValue(0);
        container.instantiateComponents();
        assertThat(calls).hasValue(1);
        assertThat(container.get(EventLog.class)).isSameAs(log);
        assertThat(calls).hasValue(1);
        container.close();
    }

    @Test
    void unusedExternalSuppliersAreNotEvaluated() {
        AtomicInteger calls = new AtomicInteger();
        Container container = container(Dependency.class);
        container.registerSupplier(
                EventLog.class,
                () -> {
                    calls.incrementAndGet();
                    return new EventLog();
                });

        container.instantiateComponents();
        container.close();

        assertThat(calls).hasValue(0);
    }

    @Test
    void supplierReturningNullIsAValidationFailure() {
        Container container = container(SupplierConsumer.class);
        container.registerSupplier(EventLog.class, () -> null);

        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }

    @Test
    void supplierReturningTheWrongTypeIsAValidationFailure() {
        Container container = container(SupplierConsumer.class);
        container.registerSupplier(EventLog.class, () -> "not an event log");

        assertThatThrownBy(container::instantiateComponents)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }

    private static Container container(Class<?>... types) {
        return new Container(List.of(types), new Diagnostics());
    }

    static final class EventLog {
        private final List<String> events = new ArrayList<>();
    }

    @Component
    static final class Dependency {}

    @Component
    static final class Consumer {
        private final Dependency dependency;

        Consumer(Dependency dependency) {
            this.dependency = dependency;
        }
    }

    @Component
    static final class FieldConsumer {
        @Autowired private Dependency dependency;

        private Dependency dependency() {
            return dependency;
        }
    }

    @Component
    static final class MethodConsumer {
        private Dependency dependency;

        @Autowired
        void setDependency(Dependency dependency) {
            this.dependency = dependency;
        }

        private Dependency dependency() {
            return dependency;
        }
    }

    @Component
    static final class First {
        private final EventLog log;

        First(EventLog log) {
            this.log = log;
            log.events.add("first");
        }

        @PostConstruct
        void init() {
            log.events.add("init-first");
        }

        @PreDestroy
        void destroy() {
            log.events.add("destroy-first");
        }
    }

    @Component
    static final class Second {
        private final EventLog log;

        Second(First first, EventLog log) {
            this.log = log;
            log.events.add("second");
        }

        @PreDestroy
        void destroy() {
            log.events.add("destroy-second");
        }
    }

    @Component
    static final class CycleA {
        @Autowired private CycleB cycleB;
    }

    @Component
    static final class CycleB {
        @Autowired private CycleA cycleA;
    }

    interface Contract {}

    @Component
    @Priority(1)
    static final class FirstImpl implements Contract {}

    @Component
    @Priority(1)
    static final class SecondImpl implements Contract {}

    @Component
    static final class AmbiguousConsumer {
        AmbiguousConsumer(Contract contract) {}
    }

    @Component
    @Priority(10)
    static final class HighImpl implements Contract {}

    @Component
    static final class LowImpl implements Contract {}

    @Component
    static final class PriorityConsumer {
        private final Contract contract;

        PriorityConsumer(Contract contract) {
            this.contract = contract;
        }
    }

    @Component
    @Name("left")
    static final class LeftImpl implements Contract {}

    @Component
    @Name("right")
    static final class RightImpl implements Contract {}

    @Component
    static final class NamedConsumer {
        private final Contract contract;

        NamedConsumer(@Name("left") Contract contract) {
            this.contract = contract;
        }
    }

    static final class NotAComponent {}

    @Component
    static final class MissingConsumer {
        MissingConsumer(NotAComponent missing) {}
    }

    @Component
    static final class OptionalConsumer {
        @Autowired(required = false)
        private NotAComponent missing;
    }

    @Component
    static final class PrivateConstructor {
        private PrivateConstructor() {}
    }

    @Component
    static final class StaticField {
        @Autowired static NotAComponent missing;
    }

    static final class External {
        @Autowired private Dependency dependency;
    }

    @Component
    static final class SupplierConsumer {
        private final EventLog log;

        SupplierConsumer(EventLog log) {
            this.log = log;
        }
    }
}
