# Changelog

## v8.2.0

### Changed

- Leisure time now records each session's earn rate in the note, and derives earned minutes from session duration × that rate. Changing the settings rate only affects sessions started afterwards, never already-earned leisure time.
- LeisureTime no longer changes unexpectedly when old days are pruned; pruned days fold their earned-minus-spent net into the carried balance first.
