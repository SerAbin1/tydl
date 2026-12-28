# Changelog

## [Unreleased]

### Fixed

- An hour is counted for task check-offs if a session overlaps it, not just start or end in that hour

## v9.1.1

### Removed

- Removed trend from Leisure left card

## v9.1.0

### Added

- Leisure minutes chart

### Changed

- Changed to consistent display format for time in app; removed redundant sign from trend display where arrow will do.

## v9.0.0

### Changed

- Leisure earn rate is now per-session, changing it does not affect existing LeisureTime.
- LeisureTime no longer changes unexpectedly when old days are pruned; pruned days fold their earned-minus-spent net into the carried balance first.
