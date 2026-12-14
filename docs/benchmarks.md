# Benchmarks

Status: living record. Baseline: `0.9.0`. Owner: performance owner. Review: every release and
whenever a start-up or per-call hot path changes.

[StartupBenchmark.resolveAndClose](../benchmarks/src/main/java/com/ultikits/zero/benchmarks/StartupBenchmark.java)
measures container creation, resolution of three components and close. This standalone JMH
project uses the locally installed `UltiKits-Zero-Paper` JAR. The benchmark excludes JAR scanning,
server startup, catalog reads and data file access. See the
[capacity guide](../website/content/docs/en/%28documentation%29/advanced/performance-and-capacity.md) for checks on a live plugin.

## Reproduce the smoke run

From the repository root with JDK 25 on `PATH`, build the library and the standalone harness.

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f benchmarks/pom.xml package
java -jar benchmarks/target/zero-benchmarks-0.9.0.jar StartupBenchmark.resolveAndClose \
    -f 1 -wi 1 -i 1 -w 1s -r 1s
```

## Historical smoke baseline

Measured on 2026-12-08 with JDK 25 (Temurin 25.0.3), Apple Silicon macOS, one fork, one warm-up
iteration and one measurement second (`-f 1 -wi 1 -i 1 -w 1s -r 1s`):

| Benchmark | Mode | Score |
| --- | --- | --- |
| `StartupBenchmark.resolveAndClose` | `avgt` | `1.187 us/op` |

The dated result predates this checkout. CI compiles the harness and imposes no timing threshold.
For performance claims, compare multiple forks and iterations on the same machine and JVM.
Record the tested revision, flags, environment and variance alongside the numbers.
