# Zero Demo — Paper `libraries` mode

This sample does **not** shade UltiKits Zero. Paper resolves
`com.ultikits:UltiKits-Zero:0.5.0` from Maven Central before the plugin is enabled.

```bash
# From the repository root, after the artifact is published (or installed locally for a test):
./mvnw -B -ntp -f examples/zero-demo-libraries/pom.xml package
```

Drop `target/zero-demo-libraries-0.5.0.jar` into `plugins/`. The first start needs network access;
later starts use Paper's `libraries/` cache. Do not also shade the library into this JAR.
