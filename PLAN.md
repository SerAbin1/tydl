# Plan: Fix "Behind" notification stale data

## Context
Dedup by day/hour prevents re-evaluation after more tasks; removing it lets counts refresh.

## Approach
Remove the `behindCheckedDayKey`/`behindCheckedHour` guard entirely. In `checkReminders()` Behind block, flush then evaluate and notify whenever behind.

## Files to modify
- `app/src/main/java/io/github/serabin1/tydl/guard/GuardService.kt`

## Steps
- [x] Remove dedup condition; always flush + check + notify if behind.

## Verification
- Counts reflect latest tasks; may notify more often.
