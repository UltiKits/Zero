# Structural debt ledger

Status: active. Baseline: `0.3.0`. Owner: architecture owner. Review: every release and quarterly.

This ledger records **exceptions that the build cannot avoid yet**. It is not a baseline: no row means
no exception, and every row must disappear by its expiry version. `RepositoryPolicyTest` fails the
build when a row is malformed or expired.

## Policy

- Every exception needs an accepted ADR.
- Rows are per type or per member; a whole package, slice or public surface is never exempted.
- An exception never crosses a major version and may not be re-granted for the same object in two
  consecutive minors.
- When the ledger reaches 10 rows, new features stop until the debt is paid.
- When a row expires without cleanup, the build fails; extending it requires a new ADR.

## Open rows

None.

## Closed rows

| ID | Closed | Outcome |
| --- | --- | --- |
| DEBT-Z001 | 0.2.0 | Every layer and slice has production code; the ArchUnit empty-should override was removed. |
