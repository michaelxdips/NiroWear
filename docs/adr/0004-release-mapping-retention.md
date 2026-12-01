# ADR-004 — Archive R8 mapping files per release build

## Status

Accepted (closes `#131`)

## Context

NiroWear enables R8 minification/obfuscation on release builds (`isMinifyEnabled = true`) while
preserving line numbers via `-keepattributes SourceFile,LineNumberTable` (`app/proguard-rules.pro`).
Previously, `app/build/outputs/mapping/release/mapping.txt` was generated during release builds
but discarded by `.github/workflows/release.yml`, making obfuscated user stack traces difficult to
deobfuscate.

## Decision

Upload `app/build/outputs/mapping/release/mapping.txt` as a workflow artifact (`release-mapping`)
on every `.github/workflows/release.yml` build rather than bundling symbol maps inside the
end-user APK.

## Consequences

- Keeps the shipping APK compact (~4.2 MB) and avoids exposing internal symbol maps in the
  distributed binary.
- Preserves exact deobfuscation mappings in GitHub Actions artifacts for maintainer triage of
  release stack traces.
