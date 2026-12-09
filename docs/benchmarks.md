# Benchmarks

Status: living record. Baseline: `0.5.0`. Owner: performance owner. Review: every release and
whenever a start-up or per-call hot path changes.

The JMH suite lives in [`../benchmarks`](../benchmarks) and is deliberately outside the library
reactor. It depends on the installed `com.ultikits:UltiKits-Zero:0.5.0` (universal) artifact, so the numbers
measure the published shape.

```bash
./mvnw -B -ntp -DskipTests install
./mvnw -B -ntp -f benchmarks/pom.xml package
java -jar benchmarks/target/zero-benchmarks-0.5.0.jar
```

## Smoke baseline

Measured on 2026-12-08 with JDK 25 (Temurin 25.0.3), Apple Silicon macOS, one fork, one warm-up
iteration and one measurement second (`-f 1 -wi 1 -i 1 -w 1s -r 1s`):

| Benchmark | Mode | Score |
| --- | --- | --- |
| `StartupBenchmark.resolveAndClose` | `avgt` | `1.187 us/op` |

This is a **smoke baseline**, not a release threshold: it detects order-of-magnitude regressions and
proves the benchmark harness still runs. Change the table only with a fresh run and the same flags;
record the host and JVM next to the number.
