# Contributing

## Development

Run `make hooks` once to install the repo's git hooks:

- pre-commit runs `ktlintCheck`, `detekt`, `lintDebug`. Tests are intentionally not run here so a failing TDD test can be committed before its fix.
- pre-push runs the full `make verify` gate: `ktlintCheck`, `detekt`, `lintDebug`, `testDebugUnitTest`.

Common tasks (see the `Makefile` for all targets):

- `make verify` — all lints plus JVM unit tests
- `make test` — JVM unit tests only (no phone needed)
- `make arch` — architecture test (domain purity)
- `make format` — auto-fix Kotlin formatting
- `make build` — debug APK
- `make install` / `make run` — install and launch on a connected phone

See `AGENTS.md` for project conventions.
