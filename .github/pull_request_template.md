## Summary

<!-- What this pull request changes, and why. English-first; Chinese may follow. -->

## Layer and slice

<!-- Required. Example: "command slice, kernel + platform layers". -->

- Layer(s):
- Slice(s):
- ADR (required for structural changes):

## Public surface

<!-- Delete when the change adds no public type or member. -->

- [ ] New public types have an API-index entry, `@since`, audience, lifecycle and thread contract
- [ ] No `.internal` type appears in a public signature
- [ ] No controlled platform type was added without an ADR

## Structure checklist

- [ ] No reverse layer dependency; no cross-slice `.internal` import
- [ ] No new `Bukkit.*` call outside `platform`/`bootstrap`; no new platform type in `kernel`
- [ ] No static mutable state, `ThreadLocal`, `ServiceLoader`, package-name string, relative resource path
- [ ] No new runtime dependency; the published POM stays dependency-free
- [ ] No new file over 600 lines; the change is in the correct package
- [ ] Every new rule has a checker and the current tree passes in this PR

## Verification

<!-- Paste the commands and their actual result counts, not "tests pass". -->

```text
./mvnw -B -ntp clean verify
```

## Documentation

- [ ] Error codes updated (if the change emits one)
- [ ] `CHANGELOG.md` updated
- [ ] `docs/architecture/rules.md` / debt ledger updated (if a rule or exception changed)
- [ ] `COMPATIBILITY.md` updated (if behaviour or promises changed)

## Size and risk

- Net line count:
- Performance impact (startup, JAR size, main-thread blocking):
- Rollback plan:
