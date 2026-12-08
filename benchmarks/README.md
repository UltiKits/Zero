# Benchmarks

A standalone JMH project, deliberately outside the library reactor. It measures the start-up path
(container construction, dependency resolution, lifecycle callbacks and close).

```bash
# From the repository root:
./mvnw -B -ntp -DskipTests -Djacoco.skip=true install
./mvnw -B -ntp -f benchmarks/pom.xml package
java -jar benchmarks/target/zero-benchmarks-0.4.0.jar
```

The benchmark is a smoke baseline, not a release gate; record changes in the pull request when a
hot path moves by more than the run-to-run noise.
