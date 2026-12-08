# Structural debt ledger

Status: active. Baseline: `0.1.0-SNAPSHOT` (M0). Owner: architecture owner. Review: every release and
quarterly.

This ledger records **exceptions that the build cannot avoid yet**. It is not a baseline: no row means
no exception, and every row must disappear by its expiry version. `RepositoryPolicyTest` fails the
build when a row is malformed or expired.

## Policy

- Every exception needs an accepted ADR, except a configuration override that has no design impact
  (such as the empty-skeleton ArchUnit setting recorded below).
- Rows are per type or per member; a whole package, slice or public surface is never exempted.
- An exception never crosses a major version and may not be re-granted for the same object in two
  consecutive minors.
- When the ledger reaches 10 rows, new features stop until the debt is paid.
- When a row expires without cleanup, the build fails; extending it requires a new ADR.

## Open rows

| ID | Rule | Object | Reason | Owner | Created | Expires | Exit condition |
| --- | --- | --- | --- | --- | --- | --- | --- |
| DEBT-Z001 | ARCH-Z02 | `ultikits-zero-distribution/src/test/resources/archunit.properties` | The M0 skeleton has no production classes, so ArchUnit would fail every rule with "no classes to check". The override keeps the empty build green while the per-rule self-tests prove each checker still fires. | runtime owner | 0.1.0 | 0.2.0 | Every layer and slice has production code; remove `archRule.failOnEmptyShould=false` and delete this row. |

## Closed rows

None yet.
