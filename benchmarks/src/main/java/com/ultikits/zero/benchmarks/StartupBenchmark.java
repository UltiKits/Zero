package com.ultikits.zero.benchmarks;

import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.internal.Container;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;

/** Measures the cost of constructing and closing a small container, the hottest start-up path. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class StartupBenchmark {

    private static final List<Class<?>> COMPONENTS = List.of(Alpha.class, Beta.class, Gamma.class);

    @Benchmark
    public int resolveAndClose() {
        Container container = new Container(COMPONENTS, new Diagnostics());
        container.instantiateComponents();
        int managed = container.managedInstances().size();
        container.close();
        return managed;
    }

    @Component
    public static final class Alpha {}

    @Component
    public static final class Beta {
        public Beta(Alpha alpha) {}
    }

    @Component
    public static final class Gamma {
        public Gamma(Alpha alpha, Beta beta) {}
    }
}
