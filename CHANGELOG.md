# Changelog

## v9.0.0

### Changed

- Leisure earn rate is now per-session, changing it does not affect existing LeisureTime.
- LeisureTime no longer changes unexpectedly when old days are pruned; pruned days fold their earned-minus-spent net into the carried balance first.
