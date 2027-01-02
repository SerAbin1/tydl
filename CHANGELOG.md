# Changelog

## [Unreleased]

## v9.4.3 

### Changed

- Reduced padding above Power button in R&T

## v9.4.2

### Changed

- Reworked the settings screen into focused sections with a jump bar, switches, steppers, validated number fields, an hour picker, and compact session sound pickers
- Exposed the 14-day stats retention option and added a confirmation before deleting older notes

### Removed

- Removed dead away-mode settings

## v9.4.1 

### Added

- Add a header to session end sounds settings for clarity

## v9.4.0

### Added

- Configurable leisure carry-over: turning "Carry over leisure time" off considers only the daily leisureTime, and turning it back on restores the accumulated balance from Obsidian
- Per-moment session-end sounds: focus session end, leisure break end, lock-in session end, pause end with no session, and pause end with a live session, each with its own toggle and sound choice

### Changed

- Session end sounds are configured independently per session and pause kind instead of one shared toggle/sound

### Fixed

- Pauses now prompt on pause end like quick pause: a session-less manual pause shows the reason prompt when its deadline arrives even while unlocked, while a paused live session resumes silently

## v9.3.1 

### Fixed

- Pause while in session now only writes a nested bullet to the session reflection

## v9.3.0

### Added

- Configurable daily task threshold for streaks, with an optional reminder notification at a chosen hour when the threshold has not been met

### Changed

- Streaks now count consecutive days meeting the configurable task threshold; lowering the threshold resets the streak from tomorrow, while raising it preserves the current streak
- Reason minimum words are now configured independently for leisure breaks, manual pauses, session extensions, and reflections; task sessions use the task text as a locked reason
- Settings options drop explanatory subtitles and hints except for the rollover hour

### Fixed

- Pausing a session now freezes its remaining time

## v9.2.0

### Changed

- Habit graph is now a ranked hour table with a 7-day strip: highest total first, shaded per-day counts, zero-hour rows hidden

### Removed

- Dead-slot reminders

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
