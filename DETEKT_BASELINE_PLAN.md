# Detekt Baseline Reduction Plan

## Aim

Shrink `config/detekt/baseline.xml` over time until it contains only findings we consciously accept. The baseline should not hide complexity in the core guard logic, and new findings must fail the build instead of being added to the baseline.

## Working Rules

- Never add a new baseline entry without an explicit decision.
- Baseline diffs must only remove entries, unless a deliberate rule/config change is being made.
- Keep each change small and behavior-preserving.
- Run `make verify` for every step.
- Do not mix behavior fixes with baseline cleanup; if a bug appears, handle it as its own TDD change.

## Direction

1. **Clean up noise in the rules first.**
   - Exclude test sources from `LongMethod` / `ComplexMethod` style rules while keeping useful test rules active.
   - Review thresholds that are mismatched to Android/Compose types (`TooManyFunctions`, `LargeClass`) and tune them to intent rather than using the baseline as a blanket suppression.
   - Remove baseline entries that disappear from config changes, and confirm they were noise rather than hidden god classes.

2. **Start with the core logic, not the UI.**
   - Prioritize `GuardEngine`, `GuardService`, `ObsidianReconstruction`, and `GuardCodec`.
   - These are where complexity actually risks behavior regressions.
   - Leave large Compose screens for last; extract them only when a real change needs it.

3. **Extract one finding at a time.**
   - Pick one baselined function/class and one rule, for example `GuardEngine.reduce` / `LongMethod`.
   - Pull out a cohesive pure piece into a named function or domain object.
   - Remove only that baseline entry.
   - Repeat; avoid broad rewrites.

4. **Keep the baseline monotonically shrinking.**
   - Track the entry count; it should go down after each cleanup commit.
   - Run detekt with an empty or reduced baseline locally to see what resurfaces.
   - Do not regenerate the whole baseline blindly.

## Preserving Behavior

- Before refactoring an untested shell path, add a small characterization test around the observable effect (often exact note content or reducer output).
- Prefer pure-function extraction with existing unit tests as the safety net.
- Refactor commits should not change tests; if a new test is needed for safety, add it first and confirm it passes against current behavior.
- After each step verify:
  - full `make verify` passes;
  - no new baseline entries appeared;
  - the intended baseline entries are gone;
  - existing tests are unchanged unless a regression test was added first.

## Order of Attack

1. ~~Test-scope and threshold cleanup; drop stale entries.~~ Done.
   - Complexity size rules (`LongMethod`, `LargeClass`, `CyclomaticComplexMethod`,
     `CognitiveComplexMethod`, `ComplexCondition`) now exclude `**/src/test/**`.
   - Removed the two `ObsidianStatsReconciliationTest` entries from `baseline.xml`
     (55 → 53 entries).
   - Remaining threshold review is still open.
2. `GuardEngine.reduce` and `GuardService.handle`: extract small pure decisions and note effects.
   - Done (`GuardEngine.reduce`): event bodies moved into `onStart`, `onEndEarly`, `onEnd`,
     `onPaused`; removed both `LongMethod` and `CyclomaticComplexMethod` entries
     (53 → 51). `Resume` stayed inline to keep `GuardEngine` at 11 functions.
   - Done (leisure-gating predicate): `TydlSettings.leisureGatingEnabled` deduplicates the
     condition in `GuardActions.checkLeisureStart`, `GuardService.extendSession`, and
     `GuardService.expiryScreen`; removed the two `ComplexCondition` entries (46 → 44).
     `MainActivity`'s fallback expiry still spells out the two toggles and should use the
     same predicate in a later step.
   - Done (`GuardService.handle`): extracted `updateSessionEndAlarm`, `maybeShowStartQuote`,
     `applyEffect`, and `dismissStaleOverlays` in the same order; removed the
     `CognitiveComplexMethod`, `CyclomaticComplexMethod`, and `LongMethod` entries
     (40 → 37). The service's `LargeClass` / `TooManyFunctions` entries remain until
     collaborators are separated.
3. `GuardService.onStartCommand` / `OverlayContent`: delegate to smaller pieces.
   - Done (`onStartCommand`): extracted `startSession` and `pauseSession`; removed the
     `LongMethod` and `CyclomaticComplexMethod` entries (37 → 35).
   - Done (`OverlayContent`): extracted `TasksOverlay`, `LockInOverlay`, `ExpiryOverlay`, and
     `DoneOverlay`; removed the `LongMethod` entry (35 → 34). Only the class-level
     `LargeClass` / `TooManyFunctions` entries remain for `GuardService`.
4. ~~`GuardCodec` encode/decode: serialize fields with a small helper/table.~~ Done.
   - `GuardCodec.encode` now assembles the same v14 fields from `encodeSessionCore`,
     `encodeSelectedTask`, `encodePause`, `encodeText`, and `encodeOptional`.
   - Removed the `CyclomaticComplexMethod` entry for `encode` (51 → 50).
5. ~~`ObsidianReconstruction.parseSessions`: split per-line parsing from session construction.~~ Done.
   - Extracted `parseHeader`, `detailBullet`, `leisureRate`, `pauseMinutes`,
     `extensionMinutes`, and `applyDetail`.
   - Removed the `LongMethod`, `CyclomaticComplexMethod`, `CognitiveComplexMethod`, and
     `ComplexCondition` entries (50 → 46).
6. ~~`TaskDisplay.display`: split wikilink and markdown-link render passes.~~ Done.
   - Extracted `replaceWikilinks`, `wikiReplacement`, and `replaceMarkdownLinks`.
   - Removed the `CognitiveComplexMethod` and `CyclomaticComplexMethod` entries (44 → 42).
7. ~~`DailyNoteRollover.ensureTodaySnapshot`: split the locked rollover pass into stages.~~ Done.
   - Extracted `rolloverLocked`, `carryBacklog`, and `applyPlan`; `ensureTodaySnapshot`
     delegates under the lock. Snapshot values and read/write ordering are unchanged.
   - Removed the `LongMethod` and `CognitiveComplexMethod` entries (42 → 40).
8. UI/Compose `LongMethod` and `CognitiveComplexMethod` findings: audit each screen for
   cohesion. If it is long because it mixes different concerns, split those concerns; if it
   is one cohesive screen, consider a reviewed suppression rather than cosmetic extraction.
   - Done (`ReminderEntry.InlineDatePicker`): extracted `CalendarHeader`,
     `CalendarWeekdays`, `CalendarRows`, and `CalendarDayCell`; removed the `LongMethod` and
     `CognitiveComplexMethod` entries (34 → 32).
   - Done (`ReminderEntry`): introduced `ReminderDraft` plus `ReminderModal`,
     `ReminderTimeField`, `ReminderDateSection`, and `ReminderActions`; removed
     `LongMethod`, `CyclomaticComplexMethod`, and `CognitiveComplexMethod` (32 → 29).
   - Done (`LogsScreen`): replaced `tagColor`'s 14-branch `when` with tag sets and extracted
     `LogsSummaryCard`, `LogsList`, and `ClearLogsDialog`; removed `CyclomaticComplexMethod`
     and `LongMethod` (29 → 27).
   - Done (`DoneScreen`): extracted `DoneHeader`, `DoneFinishButtons`, `DoneReflectionField`,
     `DoneCloseButton`, and `DoneStartAnotherButton`; removed `LongMethod` and
     `CognitiveComplexMethod` (27 → 25).
   - Done (`ReasonTimePopup`): extracted `ReasonTimeModal`, `LeisureBalanceHeader`,
     `LeisureExceededWarning`, and `ReasonTimeActions`; removed `LongMethod` and
     `CognitiveComplexMethod` (25 → 23).
   - Done (`ExpiryScreen`): extracted `ExpirySummary` and `ExpiryActions`; removed
     `LongMethod` and `CognitiveComplexMethod` (23 → 21).
   - Done (`TasksScreen`): added `TasksPopups` and extracted `TasksActionList`,
     `TaskActionItem`, `LeisureActionButton`, `TasksPromptPopups`, and `TasksTaskPopups`;
     removed `LongMethod` and `CognitiveComplexMethod` (21 → 19).
   - Done (`StatsDashboard`): added `StatCardSpec`, `StatRow`, `TodaySection`,
     `TrendsSection`, `ChartBars`, `ChartBar`, and `ChartTouchLabel`; removed `LongMethod`
     and `CognitiveComplexMethod` (19 → 17).
   - Done (`AddTaskEntry`): extracted `AddTaskField` and `AddTaskActions`; removed
     `LongMethod` (17 → 16).
   - Done (`EarlyEndScreen`): extracted `EarlyEndPrompt`; removed `LongMethod` (16 → 15).
   - Done (`MainScreen` setup condition): replaced the four-term permission condition with
     `listOf(...).any { !it }`; removed `ComplexCondition` (15 → 14).
   - Done (`MainScreen` sections): added `SessionStatus`, `sessionStatus`, `rememberNow`,
     `HeaderSection`, `StatsSection`, `CurrentSessionSection`, `SetupSection`, and
     `PermissionSetupCard`; removed `LongMethod`, `CyclomaticComplexMethod`, and
     `CognitiveComplexMethod` (14 → 11).
   - Done (`SettingsScreen` sections): moved `BehaviourSection` and
     `ProductivitySection` into `SettingsSections.kt` with `AwayModeSettings`,
     `SessionLimitsFields`, `SessionEndSoundSelector`, `ReasonMinimumFields`, and
     `IntSettingField`; removed both `LongMethod` entries (11 → 9).
9. Structural `TooManyFunctions` / `LargeClass` decisions for `GuardService`,
   `DailyStatsStore`, `ObsidianVault`, and `GuardActions`: split cohesive collaborators where
   it improves design, or consciously accept the entry. Do not raise global thresholds to
   hide them.

## Done When

- `baseline.xml` is empty or contains only a short, reviewed list of intentional suppressions.
- Core domain and guard logic have no baseline entries.
- New complexity findings fail the build and get fixed rather than baselined.
