# ADR-0009: Maven Central is the release channel

> English summary: The distribution module publishes signed sources/Javadoc artifacts to Maven
> Central; the release workflow derives the version and never hardcodes one.

- 状态：accepted
- 日期：2026-12-08
- 决策者：release owner / maintainer
- 关联：ADR-0004；`docs/ultikits-zero-design.md` §3.4、§6.9；`GOV-Z04`

## 背景

`0.1.0` attached a JAR to a GitHub release but had no `distributionManagement`, no signing and a
workflow that hardcoded `0.1.0`. The README dependency snippet therefore could not be resolved by a
consumer, and the second access mode (`plugin.yml libraries`) had no repository to resolve from.

## 决策

1. The distribution module publishes `com.ultikits:UltiKits-Zero` to Maven Central through the
   Central publishing plugin in the `release` profile.
2. Every release attaches `-sources.jar`, `-javadoc.jar`, the flattened POM, signatures and a
   `SHA256SUMS` file.
3. The release workflow derives the version from `pom.xml`, asserts the tag is `v<version>`, reads
   `docs/releases/<version>.md` and fails rather than publishing mismatched assets.
4. Central credentials and the GPG key are repository secrets; when they are absent, the workflow
   still builds and creates the GitHub release and explicitly skips deployment.
5. Internal reactor modules remain `maven.deploy.skip=true`; only distribution publishes.

## 后果

- 正面：the README coordinate is resolvable and the `libraries` mode has a real source.
- 正面：a failed signature or version mismatch fails before the release is created.
- 负面：the maintainer must configure Central and GPG secrets before a release can publish.
- 负面：snapshots are not published as consumer versions.

## 替代方案

- GitHub Packages only: rejected because consumers would need registry credentials; it remains a
  fallback by changing `distributionManagement`.
- JitPack: rejected because it does not give the project control over signatures or release notes.

## 复核日期

2027-06-30（与下一次发布方式评估同步）
