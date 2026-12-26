# Project Workflow

## Guiding Principles

1. **The Plan is the Source of Truth:** Track active work in `conductor/tracks/<track-id>/plan.md`.
2. **Spec Before Code:** Capture verified audit findings, scope, and acceptance criteria in `spec.md` before modifying production code.
3. **Incremental TDD Implementation:** Deliver small, behavior-preserving slices with unit tests covering every extracted/fixed behavior.
4. **Zero Regressions for Plugins & TV:** Preserve `:library` binary compatibility, `.cs3` plugin compatibility, and Android TV D-pad/playback smoothness.
5. **Verification Gates:**
   - Footgun scan (`footgun-scan/scripts/scan.py`) on changed code (0 `likely` hits).
   - Unit tests & Lint & Release APK build via Gradle (JDK 17 locally or GitHub Actions CI: `./gradlew assemblePrereleaseRelease androidSourcesJar makeJar` / `:app:test` / `:app:lintPrereleaseDebug`).
   - Final self-review (`simplify-changes`, `review-local-changes`, `footgun-scan`).

## Track Lifecycle

1. Create track folder under `conductor/tracks/<track-id>/` with `spec.md` and `plan.md`, and register in `conductor/tracks.md`.
2. Mark each task `[~]` while working, implement minimal fix + unit tests, verify, commit with Conventional Commits, and mark `[x]` with the short commit SHA.
3. After completing all phases, verify CI passes 100%, run final review/footgun scan, and record deferred larger items as proposed follow-up tracks.
