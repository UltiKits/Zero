# Startup benchmark

The standalone [JMH project](pom.xml) uses the installed universal Zero artifact.
[StartupBenchmark](src/main/java/com/ultikits/zero/benchmarks/StartupBenchmark.java) constructs
a small container, resolves three components and closes it.

Follow the [build commands, smoke parameters and baseline](../docs/benchmarks.md) from the
repository root. Record the JVM, machine, flags and tested revision when comparing results.
