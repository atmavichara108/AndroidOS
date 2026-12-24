# Studio Interface Guide

Embedded UI lab for AndroidOS PA. It is a **separate debug-only screen**
(`src/debug`, launcher "AndroidOS Studio"). It renders synthetic, side-effect-free
scenarios and never touches Room, the microphone, alarms, or user data. The
preview components themselves are the **shared production screens** from
`ui/` (`InboxScreen`, `DailyPlanScreen`, `TaskBoardScreen`, `ProjectsScreen`) —
the same composables `MainActivity` renders, wrapped in their own `PipBoyTheme`,
so a design change made here is the production change (host wiring and data
remain the runtime owner's lane).

Run with `bash tools/gradle-java17.sh :android-app:assembleDebug`, install, then
open the **AndroidOS Studio** launcher (or `adb shell am start -n
ru.rudra.androidos.pa/.studio.StudioActivity`).

## Layout (top to bottom)

1. **Header** — `PIP-BOY / STUDIO` title, `UI scenario laboratory` subtitle, and a
   persistent `SIMULATED` indicator. The indicator is pinned outside the scrolling
   content so it stays visible while you use the preview.
2. **SCENARIOS** — scenario selector buttons and a description of the selected one.
3. **Controls** — `Reset fixture`, `Replay session`, theme toggle, `Inspector` toggle.
4. **Lab tabs** — `Inbox` / `Today` / `Board` / `Projects` chips: the lab stages one
   screen per tab (the old stacked layout hid everything below the inbox, which
   fills the full column height).
5. **Active tab screen** — the selected production screen fed by synthetic state:
   - **Inbox**: a bounded `INSPECTOR` + sync panel scroll-box above the inbox
     (they used to be clipped below it), then the preview inbox itself.
   - **Today**: the daily plan (overdue/today/upcoming/no-due buckets) in the
     tab's own vertical scroller.
   - **Board**: the kanban (To do / In progress / Done) with project filter chips.
   - **Projects**: the projects window (aggregation cards, detail, calendar mark).

## Scenario buttons

| Button | What it shows | Why you'd use it |
|---|---|---|
| Empty inbox | No items, empty-state copy | Check the empty state hierarchy |
| Captured note | One normal inbox item awaiting approval | Check the everyday approval surface |
| Long transcript | A long Russian transcript | Check wrapping and dense text |
| Storage error | A recoverable error copy | Check failure copy and retry |
| Audio note | An audio item waiting for transcription | Check the explicit STT flow |

The selected scenario is the filled button; the others are outlined.

## Controls

- **Reset fixture** — returns to the selected scenario's original state, clearing
  approvals and error.
- **Replay session** — re-applies the recorded action list over the initial
  scenario, reconstructing the state deterministically.
- **Light theme / Pip-Boy theme** — toggles the lab chrome between the light
  color scheme and the dark Pip-Boy amber scheme (amber `0xFFFFB300` on
  near-black, shared with the Capture widget). The embedded production screens
  (Inbox/Today/Tasks) apply their own `PipBoyTheme` inside `ui/`, so the preview
  always shows the production look regardless of this toggle.
- **Inspector** — shows/hides the read-only inspector panel below the preview.

## Preview (inbox) items

Each inbox row shows:

- a `New note` field with a `Capture` button,
- a **Record / Stop** button next to the field (synthetic in Studio: toggling to
  Stop appends a voice-captured item; no MediaRecorder side effect; hidden in the
  error scenario),
- a timestamp and a state tag (`CAPTURED`, `TRANSCRIPT_EDIT`, ...),
- the transcript/note body,
- two actions: `→ Task` and `→ Event`,
- an `Approved: …` label once a destination has been approved.

`→ Task` / `→ Event` open the **approval dialog**: a `Похоже на: …` suggestion
strip (kind · confidence · project · recurring, from the classifier), then the
clarifying questions the model is unsure about — kind chips, project chips
(new/existing/none, `ПРЕДВЫБОР` marks the resolver's pick) and recurrence period
chips (`Не повторять` / `Каждый день` / `неделю` / `месяц`). **Confirm** creates
the entity, **Cancel** discards it.

For an `AUDIO` item, **Transcribe** creates a synthetic RAW transcript in Studio.
`Edit transcript` opens it for editing; changes become an `EDITED` transcript.
The same controls are intended for the production Room/Transcriber flow.

## Transcription Flow

1. Select **Audio note** in Studio.
2. Press **Transcribe** on the audio row.
3. The row shows the synthetic RAW transcript.
4. Press **Edit transcript**, change the text, and observe the EDITED status.

Production uses the same actions but delegates the work to the selected
`Transcriber`; Room remains the source of truth. No automatic/background
transcription is implied by this UI.

**Recordings** — a section under the note list showing finished recordings
(`capturedLabel · size KB`). In Studio the items are synthetic and the rows are
disabled (no `onPlay`); in production tapping a row plays the m4a.

`→ Task` and `→ Event` are the simulated approval actions. Approving a destination
adds it to `state.approvals`; the same destination cannot be approved twice for the
same item. The retry button (visible only in the error scenario) clears the error
and restores the captured fixture.

## Inspector

A read-only panel that reports the current scenario, `simulated = true`, item
count, approval set, error, and the full replayed action log. This is the
visibility layer that the UI/UX workflow relies on to confirm what the preview is
showing. It now lives in a **bounded scroll box above the inbox** on the Inbox
tab (the inbox fills the whole tab height, so anything after it was clipped).

## Board tab

- **Project filter chips** above the columns: `Все проекты` + one chip per
  project (including projects with zero tasks); a selected chip shows `✓`.
- **Cards**: title (30 chars, one line), project/due labels, `PriorityTag`
  (HIGH/MED/LOW from urgency words), and `Архив` / `Удалить` text buttons.
  `→ To do / → In progress / → Done` move buttons live under each card
  (deliberately without their own horizontal scroller — nesting one inside the
  board's scroller crashed on infinite width; fixed in `ef1ff9c`).
- **Clicking a card opens the detail dialog**: full title, project/due/repeat
  chips, priority, status chips (same `MoveTask` as the move buttons — the open
  dialog follows the new status), `Архив` (status `ARCHIVED`, card leaves the
  board and Today) and `Удалить` (tombstone, syncable). Closing the dialog or
  archiving/deleting its only card needs no extra state — the detail derives
  from the board every frame.

## Projects tab

- **Aggregation cards**: one per project (plus `Без проекта` for orphan tasks),
  showing `N OPEN` and `TODO / WIP / DONE` count chips. Projects with zero tasks
  still appear.
- **Clicking a project opens its detail dialog**: the project's tasks with
  status chips, `Архив` / `Удалить` — every task action is the board's own
  action, so the two views can never disagree (the window derives from the
  board: `projectsFromBoard`).
- **`CAL: …` chip** shows where calendar marks go (the target calendar's name);
  a task with a due date offers the calendar mark, and the result line
  (`→ календарь: …` / `✕`) appears under the window title.

## Current limitations

- Replay and state live in memory only (`remember`) and are lost when the
  activity is recreated; the Projects tab's host wiring (production nav entry,
  Room-backed data, real calendar writes) is the runtime owner's lane — in
  Studio the calendar result line is synthetic.
- There is no visual model or desktop mirroring yet.
