# LIFT — Android

Native Android build of the LIFT wellness app (Jetpack Compose). Workout and
food tracking, plus COOK meal planning, all local to the device.

## Shared code lives in dugcanlift-kit-android

The plan-link and share-link wire codecs, the ingredient parser, recipe
nutrition types, local day keys and the DUGCANLIFT palette live in
`dugcanlift-kit-android` (module `:liftcore`, package `com.dugcanlift.kit`),
not here — the same code the iOS build and the coach site's link decoder
depend on. A change there reaches every consumer, so it stays boring and
covered by the kit's own tests.

- `PlanLinkCodec` + the `Plan*` types + `PlanDecodeResult` — plan links.
- `ShareLinkCodec` + the `Share*` types — coach share links. `CoachShare.kt`
  only maps this app's stores into a `SharePayload` and calls the codec.
- `OutdoorShare` + `OutdoorShareActivity` — a link's runs, walks and hikes
  (`o` per day, all-time bests `ob`, and the trimmed last route `lr`, sent only
  when `CoachStore.sendLastRoute` is on). `CoachShare.kt` maps
  `OutdoorActivity` in; the rounding and polyline stay in the kit because every
  sender must produce the same string, checked against LIFT web's fixtures in
  `CoachShareOutdoorTest`.
- `IngredientParser`, `RecipeIngredient`, `RecipeNutrition`, `Double.trimZeros()`.
- `ShareSide` + `ShareSet.side` (kit 1.5.0) — which limb a set was performed
  with, in the set tuple's flags bits 1-2. See "Per-limb sets" below.
- `DayKey` — local `yyyy-MM-dd` day keys. `todayKey()`/`dateKey()` in
  `data/FoodEntry.kt` are one-line wrappers over `DayKey.today()`/`DayKey.make()`
  kept under their existing names so nothing else in the app had to change.
- `DclPalette` — the ARGB constants `ui/theme/Color.kt`'s `DclBg`/`DclAccent`/…
  wrap.

The app depends on it as two modules, `com.github.dougray.dugcanlift-kit-android:liftcore`
and `...:liftmap` (from 1.11.0 JitPack serves them per module; the repo-level
`com.github.dougray:dugcanlift-kit-android` is now an aggregate that would pull MapLibre
into everything), each pinned to an **exact release tag** (never a branch or `SNAPSHOT`)
in `app/build.gradle.kts`, resolved through JitPack.

For local development against a kit checkout instead of the published tag, put

```
kitPath=../../dugcanlift-kit-android
```

in `android/local.properties` (gitignored, not committed) — path is relative to
this `android/` Gradle root. `settings.gradle.kts` turns that into an
`includeBuild` with a dependency substitution for each module, so the local
`:liftcore` and `:liftmap` projects win over the JitPack artifacts with no network
resolution. Remove the line (or
delete the file) to go back to building against the pinned tag.

LIFT's own App Links (tap-to-open for shared plan/share links) are verified
through the site's `.well-known/assetlinks.json`, the same mechanism Coach
Android's tap-to-import depends on — that file also carries LIFT's release
signing fingerprint alongside Coach's, so a broken or missing entry for
either app shows up as autoVerify silently falling back to the
disambiguation sheet for that app specifically, not both.

## Per-limb sets

A set may name a limb. `WorkoutSet.side` is a `SetSide?`, and **null means
both** — which is what every set written before this means, and what every set
of a two-sided lift means now. Nothing ever fills it in by guessing, and it
never defaults to left. No side is ever inferred for data logged before the
feature; those sets stay both, which is honest.

- **The wire is fixed by the spec, not by this app.** SHARE-FORMAT puts the
  side in the set tuple's **flags bits 1-2** (`0` both, `1` left, `2` right),
  beside bit 0's warmup flag — no new tuple position, so a coach app that
  ignores flags still reads the weight, the reps and the volume. BACKUP-FORMAT
  spells it as a **named field**, `side: "left" | "right"`, omitted when both,
  because a backup is read by humans and by three platforms. A coach's plan can
  carry sides too -- see "Per-side prescriptions" below. `CoachShareSideTest`
  and `PerLimbSetsTest` pin both, the second
  against `fixtures/backup-main-no-sides.json`, a file `BackupStore.build` on
  main actually wrote — do not regenerate it from this branch.
- **A both-sided set writes nothing.** No `side` key in the backup, `0` flags in
  the link, which the codec trims away. A phone with no per-limb sets therefore
  writes the same file and the same link it wrote before the feature existed.
- **Whether an exercise is logged per side is the lifter's choice**, remembered
  by `SettingsStore.logsPerSide` under the dictionary's own key
  (`name|equipment`). `PerSideLogging.looksUnilateral` only decides where the
  toggle *starts*; the moment the lifter answers, the answer is stored and the
  guess is never consulted again — including when they turn it off for
  something that looks unilateral.
- **Logging costs one extra tap.** The L/R control starts on the side with
  fewer sets for that exercise today (`PerSideLogging.defaultSide`), so it
  alternates by itself, the header shows `L 3 · R 3` (plus `· 2 both` where
  sets predate the toggle, as the web's `countsLabel` does), and the form pre-fills
  from that side's last set or, failing that, from the set just logged — the
  first side's numbers, which is what most people are about to match. With the
  preference off, the set row is exactly what it was.
- **Grouping keys on name, equipment *and* side** (`sideKey`). An exercise's
  identity — what `historyFor` and `matchKey` match on — is still name and
  equipment, because a side is a property of a set, not of the lift; it is the
  *series* drawn from those sets that are per side. L and R are never merged
  into one line, for the reason a cable pulldown is not a machine pulldown.
- **The imbalance maths is pure** (`SideBalance`, `SideBalanceTest`) **and it
  is a port of LIFT web's `lift/sides.js`, function for function**:
  `(strong − weak) / strong` on estimated 1RM, each side taken as the **mean of
  its last three sessions** — not its best, not its latest — shown only when
  both sides have `MIN_SESSIONS` (3) in the window, with the trend comparing
  that against each side's first three and needing `MIN_FOR_TREND` (4) before
  it says anything at all. Half a percentage point of movement is noise. Three
  platforms printing different percentages from one log is worse than any of
  them printing a slightly better number, so **the rule changes in `sides.js`
  first and is ported again** — it is never improved here. A rule that decides
  what a number on a card says also cannot live in a composable's state where
  nothing can reach it.
- **Tracked and shown, never targeted** — the discipline saturated fat, sugar
  and sodium follow. No threshold, no colour, no warning, no advice. A 10% gap
  is ordinary, and what a particular one means is a question for a trainer.

## Per-side prescriptions

A coach's plan can say an exercise is done **each side** (`b: 1`: every
prescribed set on both sides, so "3 x 8 each side" is six sets) and that a set
is for **one side** (the set tuple's sixth position, SHARE-FORMAT's flags bits
1-2). PLAN-FORMAT "Sides"; spec `dugcanlift-wip-backups/coach-per-side-prescriptions-spec.md`.
The kit decodes both (`PlanWorkoutExercise.eachSide`, `PlanSet.side`, kit 1.6.0).
LIFT web's `lift/sides.js` "a coach's prescription" block is the rule, ported
function for function into `PerSideLogging` -- change it there first.

- **Old builds degrade correctly, and this is checked.** `PlanSidesOldDecoderTest`
  reads `fixtures/web-plan-per-side.txt` (Coach web's own encoder wrote it; never
  regenerate it) the way LIFT 1.11 does: accepted, both additions ignored,
  every exercise two-sided with the right count. It was first run against main
  itself, unmodified; the old path is now frozen in the test.
- **Stored set by set whenever the targets cannot say it.** `RoutineExercise`
  keeps its flattened targets as always, and gains `prescribed` (the sets one by
  one) and `eachSide` beside them -- see "A prescription is not a count and a
  set" below, which is the rule for when. Starting the session moves `prescribed`
  onto the `LoggedExercise` *when it says something about sides*, so the header's
  targets survive a relaunch and a backup (`prescribed`, `eachSide: true`, LIFT
  web's spellings, both omitted when absent); a ramp has nothing left to say once
  its sets are rows. JSON files, no schema: an older file reads with neither.
- **Accepting an each-side exercise turns "Left and right separately" on** for
  that lift. A named set alone never touches the preference: on a lift not
  logged per side the set form offers Both / L / R until that set is logged.
- **Sided sets are not pre-filled.** A pre-filled left set is a claim nobody
  made. Two-sided sets of a lift that is not each side are laid out as before,
  each with its own numbers. The form starts on the side the next unfilled
  prescribed set names and prefills from that set (switching side refills it
  until something is typed); past the prescription it is the side that is behind.
- **The header counts against the target**: `L 0/3 · R 0/3`, `R 0/1 · 2/2 both`,
  and `L 4/3` when over -- never capped. A "Coach:" line lists the prescribed
  sets, because the sided ones are not rows until they are done.
- Progression, the imbalance figure and volume read the log, never the plan.

## A prescription is not a count and a set

`RoutineExercise` has always been one set's worth of targets plus `targetSets`,
which says "3 x 8 @ 60 lb" and nothing else. PLAN-FORMAT lists a prescription's
sets individually for exactly that reason -- "Coaches ramp, and a
count-and-tuple shape cannot say 225/225/245 without special cases" -- so
reducing them to the most common value of each field, as `PlanImporter` did
until `plan-set-fidelity`, silently prescribed something the coach never wrote:
a ramp of 60/60/70 arrived as three 60s, and `[null, 5]` beside `[225, 5]`
arrived as two sets at 225, inventing the weight the coach left to the lifter.

**`Prescription` is the rule and it is not about sides.** `needsSetBySet` keeps
the coach's sets on `RoutineExercise.prescribed` whenever the targets would lose
something: sets that differ from each other, any set naming a side, or `b: 1`.
The targets are still filled in beside them -- a routine saved from a workout, a
starter split and every routine an older build wrote are nothing but targets --
and a prescription the targets say in full (three identical sets) keeps
`prescribed` null and writes byte for byte the object main wrote.
`Routine.toSession` lays out whatever was kept, each set with its own weight,
reps, RPE, duration, distance and side. `PlanSetFidelityTest` pins all of it,
including a `routines.json` from before any of this.

**Weights never convert anywhere on this path.** PLAN-FORMAT's set tuple is
pounds, `WorkoutSet`/`PrescribedSet` are pounds, and the app shows pounds --
there is no `WeightUnit` on Android, deliberately, the way there is no
kilometres toggle for Outdoor.

**`WorkoutSession.toRoutine` -- "Save as routine" -- still flattens, and that is
a separate path.** It is a lifter's own log being turned into a template, and it
synthesises on purpose (most common reps, *heaviest* weight). Nothing a coach
sent goes through it.

## Set types: supersets, drop sets, rest-pause

PLAN-FORMAT "Set types"; spec `LIFT/docs/superpowers/specs/2026-10-28-set-types-design.md`.
Coach web's `coach/prescriptions.js` is the rule and LIFT web's `lift/set-types.js` its port;
`data/SetTypes.kt` is that port again, function for function -- change it there first.

- **Read app-side, not in the kit.** Kit 1.8.0 models neither `g` nor flags bits 3-4, so
  `SetTypes.planTypes` reads them off `PlanPayload.rawJson`, walking the JSON exactly as
  `PlanLinkCodec` does (non-objects and non-array sets skipped) so positions line up. The side
  stays the kit's (`(flags shr 1) and 3`); the kind is `(flags shr 3) and 3`, **masked, never
  compared** -- a left drop set is `10`.
- **`g` is a JSON positive integer** (`2.0` is 2; strings, fractions, 0, negatives, booleans are
  not). Adjacency makes a group and a group of one is none: storage is always renumbered 1, 2, 3
  (`SetTypes.runs`), on read and on write. Kind `1` drop, `2` rest-pause, `3`/junk straight, and an
  exercise's first set is straight whatever it says -- dropped on read and never written.
- **Stored as plain fields**: `RoutineExercise.group`, `LoggedExercise.group`, `PrescribedSet.kind`,
  `WorkoutSet.kind`, under BACKUP-FORMAT's spellings (`group`, `kind: "drop" | "restPause"`), each
  omitted otherwise, so a phone with no set types writes byte for byte what it wrote before. JSON
  files, no schema -- the side-car the spec describes is for LIFT iOS's shared `@Model`s.
- **Your own routines carry kinds by position: `RoutineExercise.setKinds`.** A routine of your own
  is a count (`targetSets`), so its kinds are a list beside the count -- `List<SetKind?>`, index 0 is
  set 1. Train → a routine's **Exercises** has "Superset with next" and, on an exercise of two sets
  or more, a quiet **Drop / rest-pause** toggle (LIFT web's and Coach iPhone's label) that opens Straight / Drop / Rest-pause for sets 2..N.
  `SetTypes.routineSetKinds` is the rule, on every read and write: index 0 always null, nothing past
  `targetSets` (`withTargetSets` trims), trailing nulls trimmed, and **null when every set is
  straight**, so a routine without kinds is stored and backed up byte for byte as before
  (`RoutineSetKindsTest` pins that against a frozen copy of main's encoder). BACKUP-FORMAT
  `"setKinds": [null, "drop", "restPause"]`, LIFT web's shape; read leniently (not an array is none,
  an unknown entry is straight, a kind on set 1 is dropped). **Never beside `prescribed`**: a coach's
  kinds arrive on its sets (a kind on a later set makes it differ from the first, so `Prescription`
  keeps it set by set), and `setKinds` is neither written nor read on such an exercise.
  `askedSets` carries either kind, so `Routine.toSession` copies them onto the pre-filled sets (or
  keeps them inside a sided `prescribed`, and the set form copies the kind of the prescribed set it
  answers). "Save as routine" keeps a superset and each set's kind by position, as LIFT web's
  `fromSession` does -- except for a lift logged a side at a time, where one position is two sets.
- **The next weight counts straight sets only.** `ProgressionRule.target` asks for the straight sets
  (`targetSets` minus the kinded ones), `sessions` leaves logged drop and rest-pause sets out of a
  day's working sets wherever the kind came from (your routine or a coach's plan), and "Use" never
  fills one -- a drop set keeps its own lighter weight. Without
  that, a four-set routine with two drops never went up.
- **Shown, never graded, never sent.** "Superset A" (two) / "Circuit A" (three+) above the first
  member, "A1 · …" on each; a set reads side then kind, "30 x 12 L drop". SHARE-FORMAT has no set
  type, so a drop set reaches a coach as an ordinary set. `PlanLog`, the week card, is unchanged,
  as Coach web and LIFT web left theirs.
- **The rest follows the round** in a live session (`SessionRest`, see "Live session" below). **No watch**: LIFT Link carries neither field, so
  the watch shows the sets without types (a protocol bump in both repos if that changes).
- `fixtures/web-plan-set-types.txt` is Coach web's own encoder's output -- never regenerate it.
  `PlanSetTypesTest` pins the import, an old decoder's view (main's mapping, frozen), plans without
  types against main, and the backup; `SetTypesTest` the rules; `RoutineSetKindsTest` your own
  routines' kinds.

## Programming: equipment, rotations, the next weight

Ports of LIFT iPhone's `MyEquipment`, `RoutineRotation` and `ProgressionRule` (its CLAUDE.md
section of the same name), function for function and word for word; each test file is a port of
the iPhone's, case for case. All app-side: no new file, nothing in the kit, nothing on the wire,
nothing in the backup.

- **My equipment** (`data/MyEquipment.kt`, Home → Training settings) is stored as what the lifter
  does *not* have (`SettingsStore.equipmentNotOwned`), so an untouched phone hides nothing and
  owning everything removes the key. An exercise with no equipment listed is never hidden. The
  picker filters every match before the 40-row cap (`searchExerciseLibraryOwned`), says "Your
  equipment · N left out" and offers "Show all" for that search. `MyEquipmentTest` fails if
  `exercises.json` gains an equipment value with no switch.
- **A folder is a rotation** (`data/RoutineRotation.kt`). Up next is the routine after the last one
  started from that folder, wrapping; a blank folder ("My Routines") and a folder of one are not
  rotations. **This build records no routine on a session**: `Routine.toSession` copies the routine's
  name and gives the exercises fresh ids. So a session is a routine's when a booking's
  `startedSessionId` names it, or else by its name (trimmed, case ignored). A renamed session counts
  as no routine, a hand-logged workout given a routine's name counts as that routine, and a renamed
  routine loses its history. Order is `createdAt`, then the order in `routines.json` -- not the
  iPhone's name tie-break, because a starter split's routines share an instant. Routines lists a
  named folder in that order and marks "Up next"; Train offers "Up next: Pull · PPL" only today,
  only while today has nothing logged and no coach booked it, and only from a rotation someone has
  started.
- **The next weight** (`data/ProgressionRule.kt`) is double progression: every working set at last
  session's top weight reached the routine's reps (`askedSets`: the most any asks for, and how many
  do), as many sets as it asks for, is up 5 lb; short is the same again; short at the same weight two
  sessions running backs off about 10%, down to a step. **Pounds and 5 lb, always**: no unit and no
  plate data here, so the iPhone's bar step (two of the smallest plate) has nothing to read. A line
  with its reason and "Use", which fills only rows still exactly as the routine laid them out and
  not ticked done in a live session (the iPhone's `completedAt == nil`); outside one there is no
  tick, so a laid-out row is taken as not done. None for a routine any
  booking names, a lift logged a side at a time, a bodyweight lift, a first session, a session whose
  name matches two routines, or with "Suggest the next weight" off (`SettingsStore.suggestsNextWeight`).

## Train tools: warm-ups, lighter weeks, gyms, records, tape, sort, RIR, the routine editor, starter splits

LIFT superproject spec `docs/superpowers/specs/2026-12-02-train-from-alpha-progression-design.md`,
items 21-29, and plan `docs/superpowers/plans/2026-12-02-train-from-alpha-progression.md` (Phase A).
The rules and their words are the kit's (`WarmupRamp`, `DeloadRule`, `PersonalBests`, `Effort`,
`StarterSplitPicker`, `TapeSite`, `CopyName`); each app-side test reads the kit's fixture from
`src/test/resources/fixtures/` (`*-cases.json` + `.sha256`), copied byte for byte and never
regenerated here. **Fixtures win over spec examples.**

- **The warm-up flag** is `WorkoutSet.isWarmup`, written to JSON only when true. A warm-up row reads
  in the secondary color with "warmup"; a long press on a row (or the TalkBack action) marks it
  Warmup or Working, and the set form has a Working / Warmup choice. Left out of the next weight,
  the lighter week, records, e1RM and side balance, "Your year", "Muscles this week" and the week
  card's logged half (`LoggedExercise.workingSets`). Sent as `flags` bit 0; an iPhone backup's
  warm-ups are read from `ext.ios.sets[id].isWarmup` (`BackupStore.withIosWarmups`).
- **Warm-ups** (`data/WarmupSuggestion.kt`): "Warmups for 225 lb: 45 x 10 · 90 x 5 · 135 x 3 · 180 x
  2" and Add, under the next weight, while "Suggest warmups" is on and the exercise has a working
  weight and no warm-up. The load is the current gym's (`Gyms.roundDown`: plate math on a bar, the
  dumbbells owned, else 5 lb steps).
- **Lighter weeks** (`data/LighterWeek.kt`): "A lighter week?" at the top of Train. Never reads a
  session started from a routine any booking names, nor days inside a lighter week. State on this
  phone only (`lighter_weeks`: the last 8 `{from, to}` and `snoozedUntil`). During one, the next
  weight is `DeloadRule.line`.
- **Gyms** (`data/Gyms.kt`, `gyms` in settings, never in the backup): the first read builds "My gym"
  from `equipment_not_owned` and `plate_setup_pounds`, which are then no longer read or written.
  `SettingsStore.equipmentNotOwned` / `plateSetup` read and write the current gym. Training settings
  lists gyms (Equipment, Plates and bars, Dumbbells). "Gym: Home" shows on Train only with two or
  more. A dumbbell lift steps to the next dumbbell owned and backs off to the heaviest at or under
  90%.
- **New bests** (`data/NewBests.kt`): under the day's last session, worked out when shown, never
  stored. A lift is name, equipment and side; a day's sessions are pooled.
- **Tape** (`data/TapeStore.kt`, Home → Body weight → Tape): inches, one reading per day and site.
  It travels in the backup as `data.tape` and in Send to Coach as `tm`.
  `TapeTest` checks the `tm` this build writes against LIFT web's own output
  (`tape-share-expected.json`), as text, so site order counts.
- **Sort** (`data/ExerciseSort.kt`, `exercise_sort`): Recent, Most done, A to Z in the picker, on the
  chips of your own lifts and on search before the 40-row cap. Identity is name|equipment.
- **RIR** (`data/EffortDisplay.kt`, `shows_effort_as_rir`): display only, one process-wide scale.
  Every line that prints effort goes through it. Storage, backup, CSV and both formats stay RPE; a
  typed RIR stores `10 − RIR`, and outside 0-10 is refused on either scale (`effort-cases.json`).
  Tests that set RIR put RPE back in `@After`.
- **Routine editor** (`RoutineEditorScreen.kt`, rules in `data/RoutineEditing.kt`): Edit on a routine
  card, never for one a booking names. Arrange on each folder header moves an exercise up, down or
  to another routine by menu; a moved exercise leaves its superset and both routines are
  regrouped. "Copy a routine in" uses `Routine.duplicated` (the same function as the Cook branch) and
  `CopyName.next` only when the name is taken in the folder. Done saves. **No drag** yet: the
  menu is the whole of it.
- **Starter splits**: `assets/splits.json` + `splits.sha256` are the kit's (26 routines, 12 folders);
  `StarterSplitsTest` checks the hash. Ready-made asks "Days a week" (`split_days`, default 3) and
  reads the current gym, lists the strength splits that fit with every exercise shown, "Add these N
  routines", then "Mobility and runs".

## Live session

A port of LIFT iPhone's live session tools (lift-ios #58, its CLAUDE.md "Live sessions" and the
`SessionRest` paragraph of its set types section; LIFT superproject
`docs/superpowers/plans/2026-10-28-build-plan.md`, "Done"). Word for word on screen. The rules are
pure Kotlin with the iPhone's tests ported case for case: `SessionRest` (`SessionRestTest`),
`RestTimer`/`RestCountdown`/`RestBetweenSets` (`RestTimerTest`), `PlateMath`/`PlateSetup`/`BarKind`
(`PlateMathTest`) and `LiveSessionScreen` (`LiveSessionScreenTest`). Composables only draw.

- **A mode of the workout card, not a screen of its own.** Today's workout offers "Start live
  session"; once started it reads "Live session" with End, and every set row gets a done tick.
  One at a time: starting another workout moves it. A workout is complete without ever starting one.
- **A tick is not a log entry.** The rows are the same `WorkoutSet`s the log already has (laid out
  by `Routine.toSession`, or added with Add set); ticking writes nothing to `workout_log.json`. The
  live session and its ticks are `LiveSession`, in `SharedPreferences` (`LiveSessionStore`), on this
  phone only -- so the backup file, the CSV export, Send to Coach and the watch link read exactly what
  a hand-written log gives them. The iPhone keeps its tick as `completedAt`, but only in its own
  `ios` section of the backup, which no other build reads. End forgets the ticks; deleting a set,
  removing an exercise or deleting the workout takes its ticks and any rest they started.
- **The rest.** Ticking starts "Rest between sets" (Home → Training settings, 30 s to 5 min in 15 s
  steps, 90 s until someone moves it; `RestBetweenSets.resolved`, the iPhone's
  `WatchPlanSettings.resolvedRestSeconds`). There is no prescribed rest to prefer: a routine and
  PLAN-FORMAT's set tuple carry none. The next tick restarts it, unticking the set that started it
  takes it back, End ends it. The banner at the foot of Train counts down with −15 / +15 / Skip,
  says "Rest over" / "Back to Bench Press (Barbell)", and goes by itself two minutes later. Kept in
  `SharedPreferences`, so Android ending LIFT mid-rest loses nothing.
- **Set types** (`SessionRest`): a superset or circuit goes round by round, a tick inside a round
  starts no rest and says "Next: Seated Cable Rows", the round's last tick starts the full rest; no
  rest before a drop set ("Drop set next"); 15 seconds before a rest-pause set. The order and
  kinds are the session's own `LoggedExercise.group` / `WorkoutSet.kind`.
- **The lock screen: an ongoing notification, not a new permission** (`RestNotifications`, the
  counterpart of the iPhone's Live Activity). A silent, ongoing "Resting · Next: …" whose system
  chronometer counts down to the end and times itself out there, then "Rest over" / "Back to … ."
  with LIFT off screen. Both use `POST_NOTIFICATIONS`, which route recording already declares; the
  session asks for nothing, and without the grant nothing is posted and the timer runs on screen.
  "Rest over" is posted by a timer in the running app or, for a phone asleep or a process Android
  ended, by `RestOverReceiver` (not exported) from `AlarmManager.setAndAllowWhileIdle`, which needs
  no permission. **That alarm is inexact** -- an exact one needs `SCHEDULE_EXACT_ALARM`, which would
  change `PermissionsPinTest` -- so with the phone asleep the alert can be late; the countdown never
  is. With LIFT on screen nothing is posted and the phone taps instead, as the iPhone shows its
  alert in the foreground as a sound only. Never add the exact-alarm permission to fix lateness.
- **The screen stays on** during a live session (`LiveSessionEffects` at the root, so on every
  tab), through the view's keep-screen-on flag, which needs no permission. "Keep the screen on" in
  Training settings, on by default. Past eight hours a session no longer holds it, and the root waits
  for that moment.
- **Plate math**: "Per side: 45 · 25" for a lift on a bar (`BarKind.of`, name and equipment), under
  the Weight field of Add set and, in a live session, under each set not yet ticked -- this build's
  rows have no editor to show it in, which is where the iPhone puts it. Not greedy: fewest plates,
  then heavier first; when the rack can't make it, "Your plates make 185 lb, 40 short." **One rack,
  in pounds** (`SettingsStore.plateSetup`): every weight here is pounds, where the iPhone keeps one
  rack per unit. Training settings → Plates and bars holds the four bars and the pairs of each plate.
- **Shown, never graded.** No count of sets done, no streak, nothing sent: ticks never leave the
  phone. Nothing here is in the backup file, and the settings are on this phone only.
- **The watch is not told the rest**: `WatchPlanMapper` sends none, and the Wear app rests for its
  own default. Sending it is a LIFT Link change in both repos.

## Training history in and out as CSV

Home → Your data → "Import from Strong, Hevy or FitNotes" and "Export training as a spreadsheet
(CSV)". A port of LIFT iPhone's `WorkoutCSV` (its CLAUDE.md section of the same name, build plan
item 13), function for function and word for word. `data/WorkoutCsv.kt`, pinned by
`WorkoutCsvTest`, a port of the iPhone's tests case for case against **its fixtures, copied
unchanged** into `fixtures/csv-*.csv` -- never regenerate them from Kotlin. Both files go through
the Storage Access Framework (`OpenDocument` / `CreateDocument`): no storage permission, nothing
sent anywhere.

**None of the three apps publishes its export format.** The shapes were read from real exports
people have published, so the reader is strict: a file it can't place is refused, never half-read.

- **Strong** comes in two layouts. The semicolon one says `Weight (kg)`. The comma one names **no
  unit**, so the import dialog asks and builds nothing until it is answered. `Set Order` `W` is a
  warm-up, `D` and `F` working sets; `Note` and `Rest Timer` rows are not sets.
- **Hevy** says its unit in the header (`weight_kg`/`weight_lbs`, `distance_km`/`distance_miles`)
  and writes dates in one of two shapes. **FitNotes** says the unit on every row, and one file can
  mix them; one workout a day.
- Numbers are digits and a point only; times carry no zone and are read as local time;
  "Bench Press (Barbell)" splits into a name and equipment.
- **A day this phone already has training on is left alone and counted**, never merged into, so a
  second import of the same file adds nothing. A session with no exercises is not training.

Where this build differs from the iPhone, and why:

- **Weights become pounds**, rounded to the hundredth, because every weight here is pounds.
- **A zero is a blank.** Set fields are optional here; "0.0" on a pull-up is a bodyweight lift, not
  a 0 lb load, and an all-blank set is dropped.
- **Warm-ups are kept as warm-ups** (`WorkoutSet.isWarmup`, since the Train tools) and counted in the
  dialog before Import. Before the flag existed they were left out, because a warm-up stored as a
  working set would count in volume, the next weight and the muscles; now those leave it out.
- **FitNotes' category is read but not kept**: a logged exercise has no muscle field here.
- **Two workouts on one day stay two sessions**, because a day here can hold several; the iPhone
  has one day and folds them into it.
- **The export is the iPhone's file**: one row per set, `Weight (kg)` converted from pounds, blanks
  blank (a set with no weight or reps leaves the cell empty, where the iPhone writes `0`), and the
  Warmup column written from the flag. Decimals drop a bare trailing point (`1.00` is `1`, the iPhone would write `1.`).
- Imported sessions are ordinary sessions: they are in the backup file and Send to Coach like any
  other, as imported days are on the iPhone.

## Progress: the year, muscles, body weight, photos

Ports of LIFT iPhone's `ProgressRules`, `ProgressCards` and `ProgressPhotos` (its CLAUDE.md
section of the same name; LIFT superproject `docs/superpowers/plans/2026-10-28-build-plan.md`,
items 9-12), word for word on screen. The rules are `data/ProgressRules.kt`, pinned by
`ProgressRulesTest`, a port of the iPhone's tests case for case. **Counting, never grading**: an
empty week is a column of empty squares, and "No sets yet" lists muscles with nothing said about
them.

- **Your year** (Train, under Outdoor's highlights) is every day of the last 53 weeks as a square,
  the reader's first weekday at the top. Levels are fixed steps of a day's sets -- 1-9, 10-19, 20 or
  more -- not quartiles, so a day reads the same next month. Days after today draw as nothing.
  **Every working set counts**: warm-ups are left out, as the iPhone leaves them out.
- **Muscles this week** (Train) counts sets per primary muscle, the reader's first weekday to today.
  This build's logged exercise has no muscle field, so the muscle comes from `exercises.json` by
  name and equipment, then by name alone (`MuscleWeek.lookup`, keyed as `matchKey` is). An exercise
  it can't place is counted as unplaced and said in words, never guessed. A list with bars, not a
  body drawing: a drawing needs artwork LIFT can license.
- **Body weight** (Home, under Training) is the day-keyed weights the calculator already records
  (`CoachStore.bodyweights`), the same ones the backup's `weights` and Send to Coach carry. Keyed by
  day, so logging again replaces today's. The chart is the last 90 days on a date axis, drawn on a
  Canvas, with the goal as a dashed line. **Pounds**, like every weight here. The goal is
  `SettingsStore.bodyWeightGoalLb`, on this phone only as the iPhone's `bodyWeightGoalKg` is: not in
  the backup, never sent; no key is no goal.
- **Progress photos** (Home → Body weight → Photos, `data/ProgressPhotoStore.kt`, pinned by
  `ProgressPhotoStoreTest`) are files in `filesDir/ProgressPhotos`. **Never records, never in a
  backup file, never sent.** A photo is megabytes and the backup copies the stores whole.
  - Picked with the system Photo Picker (`PickVisualMedia`), which needs **no permission**; where a
    phone has no picker, androidx falls back to the document picker, which needs none either. No
    camera button: the iPhone has none, and `ACTION_IMAGE_CAPTURE` would need the CAMERA runtime
    grant because the manifest declares CAMERA for the barcode scanner.
  - Each is decoded upright (its EXIF orientation applied to the pixels), cut to at most 2048 px on
    the long side and re-encoded as JPEG, which writes no metadata, so the location is gone.
  - `filesDir` is app-private and credential-encrypted. Cloud backup excludes it
    (`data_extraction_rules.xml`); a direct phone-to-phone transfer carries it, as it carries the
    rest of the log -- the one place that rule already allows.
  - A before/after slider compares two photos; long-press (or tap) a photo to delete it.

## What you were asked to do, and what you did

`PlanLog` puts the week a coach booked beside the week this device logged, as a
card on **Train**, under the coach's card for the day and above the routines
(`PlanWeekCard`, placed by `WorkoutScreen`'s `planWeekBlock`). **A port of LIFT
web's `lift/plan-log.js`, function for function**, the way `SideBalance` is a
port of `sides.js`: the rule changes there first and is ported again, because
three platforms describing one week differently is worse than any of them
describing it slightly better. `PlanLogTest` is a port of
`lift/plan-log.test.mjs`, case for case.

**It is a week, and that argument is load-bearing.** Train shows one day at a
time and `Next` is disabled past today, so a booked Wednesday is invisible on
Thursday and a booked Friday can be read nowhere else on the phone. A marker on
the day screen would only restate what the day screen already shows. One day is
open at a time, and by default it is the day Train is showing; a row opens it and
moves Train there when Train can show it. The arrows skip to weeks a coach
actually booked (`adjacentWeek`) and are disabled, never hidden, when there is
none. Weeks run **Monday to Sunday** (web's `WEEK_STARTS_ON`), not a rolling
seven days: a rolling window would move a booked Tuesday out of "this week"
overnight and describe one plan two ways on two consecutive days.

**Nothing new travels and nothing new is stored.** No wire change, no new file,
no new key, no new permission -- the card reads `scheduled_sessions.json`,
`routines.json` and the log exactly as they already sit on disk.

**The ask is read from the stored plan, never from the logged session.** This is
where Android's storage differs from web's and the port had to think:
`Routine.toSession` copies a prescription's numbers into the session's set rows
and carries `prescribed` onto the `LoggedExercise` *only when it says something
about sides*, so the moment a lifter edits a set the session no longer says what
was asked for -- and for a ramp it never did. `PlanLog.bookings` resolves each
`ScheduledSession` against the `Routine` it names, and the ask is
`RoutineExercise.askedSets`: **`prescribed` set by set, and the flattened targets
only where they say the whole of it.** `Routine.toSession` reads the same
`askedSets`, so there is one place that knows how a prescription expands. Reading
`targetWeightLb` instead would print a ramp of 225/225/245 as three 225s -- the
flattening `plan-set-fidelity` removed from the importer, reintroduced at the
other end. `PlanLogImportTest` pins it through the real importer.

**Which session answered a booking is recorded, and pooling is the fallback.**
`ScheduledSession.startedSessionId` is web's field under web's own spelling,
written by the one place a booking becomes a session -- Train's "Start" on the
coach-scheduled card, which saves the `WorkoutSession` and then calls
`ScheduledSessionRepository.markStarted`. Without it a booked day was compared
against *everything* logged on it, so a second session that repeated a planned
lift folded into the comparison instead of falling to "Also logged".

It only ever picks a session out of **its own day**: a session logged the day
after the one it was booked for is still a booked day with nothing logged plus a
day of its own. Pooling stays, unchanged, for a booking with no id -- every
booking written before this, every session logged without pressing Start -- and
for one whose session has since been deleted, which resolves to nothing and
reads the day. Two bookings on one day, each started, leave the later one
holding the comparison: web's behaviour, ported rather than tidied.

Started routines from the **library** are not marked. A routine is reusable by
definition and starting it must not consume a booking, which is the same line
web's `startPrescribed` draws.

**The coach's name is stored on the booking, and read in one place.** `n` is a
head key PLAN-FORMAT has always carried and `PlanImporter` used to drop, so the
card signed every week "From your coach". It now signs it web's way — the names
of the bookings *inside the week on screen*, each once, `From Doug · Sam` for two
coaches, and `PlanLog.SENT_BY` when none of them named anybody, which is exactly
what a plan accepted before this field existed reads as. `PlanLog.sentBy` is the
port of web's `sentBy`; `PlanWeekCard` prints it above the head and **a name
reaches no other line of the card**, which `PlanLogTest` pins by reading
`lines()`.

`ScheduledSession.fromCoach` holds it, under web's own spelling, because a
booking is the one record of a plan that never leaves the device:
`scheduled_sessions.json` is in no backup and no share link, and a
`WorkoutSession` is in both. **It is not `PlanPayload.coachName`** — the pinned
kit decodes that as `optString("n", "Your coach")`, so a link that named nobody
and a coach called "Your coach" arrive indistinguishable. `PlanImporter.coachName`
reads `n` off `payload.rawJson` instead, the way `RoadPicks.fromPlan` does, and
trims it and collapses its whitespace: the name is free text from somebody else's
app, an HTML paragraph collapses newlines for nothing and a Compose `Text` does
not. **The sentence itself is never shortened** — three builds share it — so a
name with no end to it is the view's problem, answered in the view
(`maxLines = 2` and an ellipsis).

**Warm-ups are dropped in `loggedIn`** (`LoggedExercise.workingSets`), as web
filters them out of both halves; the asked half never holds one, because
PLAN-FORMAT never sends a warm-up.

**Sides are `PerSideLogging`'s, not a second reading.** `targetsLabel` is the
same `L 3/3 · R 2/3` the session header has shown since per-side prescriptions
shipped, called with the same arguments, so the card and the session cannot
disagree about a limb; `sideCountLabel` gained a list overload for it rather than
a copy. A day still ahead shows `Each side · L 4 · R 3` (the prescribed card's
sentence) instead, because `L 0/3` on a Friday is a nought nobody has had the
chance to earn.

**`PlanLog.setNumbers` prints both rows, and the session card's own rows too.**
PLAN-FORMAT's set tuple and SHARE-FORMAT's are the same six fields so nothing has
to be transposed to compare them, and one row above the other is what that was
for -- so `formatSet` delegates to it rather than keeping a second spelling. The
field order is this app's existing one (`@8` before the clock), not web's: the
logged rows under this card have read that way since long before it existed.

**Meals are stated, never answered.** A coach can book meals as well as sessions
(`m`), and accepting a plan files them as `PlannedMeal`s beside the ones placed
in Cook. The card lists the ones a coach booked -- `Dinner · Beef Chilli ·
2 servings`, under `Meals`, with `2 meals booked` on the day row and
`3 meals booked` in the head -- and says **nothing whatever about what was
eaten**. Coach's card does the other half too: the foods a client stamped with
that slot, a count above them so `Nothing logged at lunch` cannot read as `they
ate nothing`, and a note disclaiming a join Coach cannot make. None of that half
is here: the food log is on Food, dated, and reading it back to the lifter in the
third person tells them nothing they did not already know. So no per-slot
verdict, no food count, no macros beside a booked dish, no figure for meals
eaten, and no meal footer. **`PlannedMeal.loggedFoodEntryId` means this device
really does know a planned meal was logged, and it is still not printed**: a tick
on some rows and a blank on the rest is a score with the numbers filed off, and
Cook's own plan already shows it where `Log it` can act on it. `PlanLogTest`
reads the card with no food logged, one dish logged and all of them, and pins the
three as identical lines -- and reads `PlanLog.kt`'s own source for the tokens
too.

What that leaves is the thing no other screen gives: **the food booked for a day
you cannot reach.** Cook's plan shows seven days from today and Train shows one.
`to do` carries a booked meal as it carries a session, a past day booked only for
food carries **no verdict word at all** (there is no `not logged` for a meal), and
**a plan of meals with no training is now a card** where before there was none. A
day booked for food that was trained anyway is **one row**
(`… · not booked · 2 meals booked`), because tapping a row navigates by date.
Once meals are in the head the training figure says what it counts
(`3 training days, 1 logged`), so `logged 1` cannot be read against the total.

**Only a coach's meals.** `PlannedMeal.fromCoach` (a Boolean) plus
`PlannedMeal.coachName` are the marker -- web keeps the same fact in one field,
`payload.n || true`, and Kotlin has no such union. A dinner the lifter placed is
theirs to move, and holding it up on a card headed "your coach's plan" would make
an expectation out of their own note-taking. In the **backup** it is web's
spelling and web's shape: `fromCoach` on a `plan[]` row, the coach's name or
`true`, omitted entirely for the lifter's own and read leniently, so one file
moves between the three builds and a restore does not empty the meals half of the
card. LIFT iPhone cannot add a column -- `PlannedMeal` is LiftKit's shared
`@Model` there -- so it keeps a `PlanMeals` side-car in `UserDefaults` instead and
writes the same `fromCoach` into the same file. **A week a coach booked no meals
in reads exactly as it did**, which `PlanLogTest` pins line for line, all 35 of
them, against the card as it shipped; LIFT web and LIFT iPhone pin the same 35.

**Nobody is graded.** No score, no percentage, no streak, no colour on a day
nothing was logged against, nothing carried between weeks. The words are Coach's
-- `logged`, `not logged`, `not booked`, `Asked` / `Logged` -- so a lifter and
their coach describe one week the same way; `to do` is this side's own, because
only the person living the week has a day that has not happened yet. Coach's
`outside the log they sent` cannot arise (the log is right here) and Coach's
footer is a sentence about somebody else, so this card has its own. `lines()`
flattens every sentence the card can produce, and the line-discipline tests read
that rather than a screen. A week that books nothing is **no card at all**, never
an empty frame explaining itself.

## Road Food

Macro-friendly picks at fast-food chains and gas stations, ranked against what
is left of today, reached from Food ("Road Food"). Spec:
`dugcanlift-wip-backups/lift-road-food-spec.md`.

- **The ranking is a port of LIFT web's `lift/road-food.js`, function for
  function** (`data/RoadFood.kt`, tested by `RoadFoodTest`, itself a port of
  `road-food.test.mjs`): fits at or under what is left; a separate "A little
  over" group up to 10% over (compared as `kcal x 10 <= left x 11`); nothing
  beyond; protein per 100 kcal, then lower sodium, then name. No goal: protein
  per 100 kcal alone, and the screen says so. Unknown protein or sodium ranks
  after known, never as zero. As with `SideBalance`, **the rule changes in
  `road-food.js` first and is ported again**.
- **"What is left" is `remainingFor` (`data/Remaining.kt`)**, the one function
  Home's and Food's "kcal left" read too. Do not compute it a second time.
- **Log it** writes an ordinary `FoodEntry` for today in the chosen meal, so it
  reaches the day's totals and Send to Coach like any food. Saturated fat, sugar
  and sodium travel where the item lists them and stay null where it does not.
- Tracked and shown, never targeted: sodium, sugar and saturated fat are plain
  text on each row. No location of any kind and no new permissions: the person
  picks the chain. Recent chains are `SettingsStore.roadFoodRecent`, not backed up.

**Two dates, and the warning keys off the chain's.** `checkedOn` is the day a
person read a chain's chart; `publishedOn` is the date the chart **states about
itself**, optional and only as precise as the document is -- `"2021-03-29"`
where Whataburger's says "as of March 29, 2021", `"2022-11"` where Burger
King's says only "NOVEMBER 2022", and absent where the document states none.
`RoadFood.ageDate` picks the first over the second, and `isStale` measures six
calendar months from it, so a 2021 chart read this morning says so:
"These numbers are from the chain's chart dated Mar 29, 2021." A chain with no
document date keeps the older sentence word for word. Both dates are on screen
("Published Nov 2022 · checked Sep 23, 2026"), because what a chain published
and when someone read it are different facts.

**The data, and how the real file drops in.** One file,
`dugcanlift-kit/data/road-food.json`, the same on every platform. It goes into
this app **unchanged** as `app/src/main/assets/road-food.json` -- that one file
is the whole drop-in; no code changes. Until it is there:

- `app/src/debug/assets/road-food-sample.json` is a fixture with obviously fake
  names ("Sample Burger Co"), copied from LIFT web's
  `lift/fixtures/road-food-sample.json`. It is in the **debug** source set only,
  so no release can contain it. `RoadFoodStore` reads `road-food.json` first and
  falls back to the sample only when that is absent, so once the real file is in
  `main` a debug build shows it too.
- A release without the real file shows **no Road Food button** at all
  (`RoadFoodStore.isBundled`), rather than a screen with nothing in it.
- `RoadFoodTest` fails if the sample ever appears under `src/main/assets`, and
  once the real file is there it parses it and fails on any Sample/Example/
  Fictional/Placeholder/Test name. The Road Food assets are declared inputs of
  the unit-test task, so dropping the file in reruns it.
- **`road-food.sha256` is the kit's checksum of those bytes**, copied in beside
  the JSON, and `RoadFoodTest` hashes the asset and asserts it matches. Every
  other check here is on the data's *shape*, and a copy three chains behind
  passes all of them, so nothing else here would ever say the file had fallen
  behind.
- Refreshing the numbers is the same drop-in: replace the file, release as usual
  -- but **replace `road-food.sha256` at the same time**, from the same place.

**When the checksum test fails**, copy `road-food.json` *and* `road-food.sha256`
from `dugcanlift-kit/data/` over together. Never edit either file here, and
never re-write the checksum by hand to make the test pass: the kit writes it
with `node data/validate-road-food.mjs --write-checksum`, and the other four app
repos pin the same one, so a hand-written hash only moves the failure somewhere
further away. The debug fixture is pinned the same way against
`road-food-sample.sha256`, and is shared with LIFT web and lift-ios, so changing
it means changing it in all three repos.

**Avoiding allergens is one-sided on purpose** (`RoadFoodAllergens`, a port of
LIFT iPhone's, tested case for case by `RoadFoodAllergensTest`; LIFT web has no
filter yet, so the iPhone is the reference and the rule changes there first).
The data is what each chain's own chart says an item **contains**
(`dugcanlift-kit/data/README.md` "Allergens").
- An item containing something avoided is hidden and counted.
- An item the chart is silent on (no `allergens`), or an avoided allergen the
  chain's `allergensCovered` does not name -- absent covers nothing -- stays on
  screen with "Milk not stated". A list that hid only what it knew about would
  read as safe when it is not. Nothing says "safe".
- The note under the Avoid row has three cases, keyed on `allergenSource` and
  `allergensCovered`: no chart read; a chart that lists contents but never says
  what it covers, so it hides and never clears; a chart that says both. Every
  case says cross-contact is not covered. Same words on all three LIFT builds.
- The avoid list is `SettingsStore.roadFoodAvoid`, shared by every place, on
  this phone only; avoiding nothing removes the key.

**A meal can be put together before it is ordered** (`RoadFoodMeal`, a port of
LIFT iPhone's, `RoadFoodMealTest`). "+" on a row adds it to a tray pinned under
the list: "2 items · 520 kcal · 40 g protein · fits, 380 kcal to spare",
against the same `remainingFor` the list ranks with, each item rounded as its
entry will be. "Log meal" logs each item as its own entry through
`RoadFood.entryFor`, exactly as "Log it" does. Only what `RoadFood.canLog`
accepts can be added -- a calorie figure, which is this platform's rule (the
iPhone also needs protein, carbs and fat). The tray is not kept across places,
and at the gas station it totals against every snack, not just the category on
screen. Nothing goes on the wire.

**A coach's picks.** A plan link can carry `rf`, a flat list of Road Food item
ids a coach is happy with for this client (`coach/PLAN-FORMAT.md` "Road picks").
`RoadPicks` holds them, `SettingsStore.roadPicks` stores them, and
`RoadFood.withPicks` (the port of `road-food.js`'s own `withPicks`) puts them on
screen.

- **The wire is read app-side, not in the kit.** `PlanPayload` has no field for
  `rf`; `RoadPicks.fromPlan` reads it off `PlanPayload.rawJson`. One JSON key is
  not worth a kit release, and this way the pinned decoder stays exactly the
  decoder `PlanRoadPicksOldDecoderTest` freezes.
- **What arrives replaces what is held, whole. A plan with no `rf` changes
  nothing** -- absent is what every older Coach and every "here is a recipe"
  send looks like, so it is silence, not a retraction. Clearing is done here, on
  the Road Food screen.
- **What a pick does is sort to the top of its group, marked.** Nothing else
  moves: the same items fit, in the same order among themselves, and an item
  more than 10% over what is left stays hidden picked or not. The label is
  "Doug's pick" / "Your coach's pick" (`RoadPicks.label`), in **weight, not
  colour** -- it names what a coach marked, it does not grade the food.
- **An id this build's `road-food.json` does not have is skipped, silently, and
  never counted.** The coach's copy and this one are two builds updated at
  different times. Nothing is filtered away on arrival, so an item that comes
  back shows its pick again.
- **On this phone only**, like `roadFoodRecent`: not in the backup, matching
  LIFT web's `STORED` list.
- Tracked and shown, never targeted: no score, no colour, and nothing anywhere
  about what was eaten instead.
- `PlanRoadPicksOldDecoderTest` pins what a build that never heard of `rf` does
  with the same link, against main's frozen mapping.
  `fixtures/web-plan-road-picks.txt` is Coach web's own encoder's output --
  never regenerate it from Kotlin.
- The plan dialog does not navigate after an import -- it never has, for meals
  or training either -- so a picks-only plan says where the picks went instead
  of going there. LIFT web opens its Road Food screen; that is the one place
  this deliberately differs.

## Recipe catalogue

Cook -> New recipe -> **Browse the catalogue**, beside "Paste a recipe": 622 recipes to
browse, search and copy into the library. A port of LIFT iPhone's `RecipeCatalogView`, its
wording and rules; the data rules are `data/RecipeCatalog.kt`, a port of LiftReference's
`CatalogRecipe`/`CatalogEntry`, tested case for case by `RecipeCatalogTest`.

- **The data is `assets/recipes.json`**, the kit's JSON export of LiftReference's `recipes.db`
  (`dugcanlift-kit/Tools/export_recipes_json.py`), with **`recipes.sha256`** beside it.
  `RecipeCatalogTest` hashes the asset against it, as `RoadFoodTest` does for Road Food. When it
  fails, copy both files from `dugcanlift-kit/data/` together; never edit either here, and never
  write the checksum by hand.
- **Nothing is re-costed.** The catalogue's macros and its `nutritionNote` are already decided.
- **A null `servings` is a source that stated no yield** (every `gutenberg-*` book). The detail
  shows a stepper (1-48, starting at 4) for **every** one of them, including those with no
  macros, because the copy stores a serving count either way (`statesNoYield`). Where they carry
  whole-dish totals, the per-serving figure is the total divided by the count at the moment of
  Add, **stored as the raw quotient, unrounded**. A published per-serving figure never moves
  with anything. Never guess a yield.
- **A whole-number macro on screen rounds half away from zero** (`RecipeCatalog.wholeNumber`),
  never truncates: Beef Pot Pie at 4 servings reads 225 kcal. With no search typed, all 622 are
  listed by name. These four rules are the ones every catalogue build follows.
- **Add is an ordinary library recipe**, saved through `RecipeRepository.addRecipe`, its
  ingredients the raw lines through `ingredientsFromLines` -- the editor's own path. Attribution,
  licence and the note travel in `sourceTranscript`; every recipe's `license` and `attribution`
  are on its detail, and the list carries "Credits and licences" (CC BY-SA asks for the credit).
- **Search** is every query word beginning a word of the name, summary or country code (the
  columns the iPhone's FTS5 index holds), case and accents ignored, 40 results, two-character
  floor. No SQLite here, so no `bm25` and no Porter stemming: name hits rank first, then the
  shorter name, and a plural query word falls back to its singular.
- An asset, never a request.

## Dough, recipe search, recipe Share and Print

LIFT superproject spec `2026-11-13-dough-and-shopping-list-design.md` (sections 1.5, 2, 3) and plan
`2026-11-29-dough-and-shopping-list.md`, Phase A. The rules every build shares are the kit's
(liftcore 1.12.0): `DoughFormula`, `DoughStyles`, `RecipeText`, `ShoppingAmountFormat`, pinned by
dugcanlift-kit's `data/*-cases.json`. Never a local copy of the maths or the words.

- **Cook -> Dough** (`DoughSection.kt`), last in the picker. A calculator: in memory only (saveable
  across recreation), starting at Neapolitan's defaults. The input rules are `data/DoughSave.kt`'s
  `DoughState`, the two web builds' rules: a new style resets pieces, piece weight, diameter and
  percentages and keeps the yeast type and fermentation; a new yeast type or fermentation keeps
  edited water, salt, oil and sugar and puts the yeast back to the style's converted figure; a
  blank, junk or negative percentage reads as 0; typing a piece weight clears the diameter.
- **Save as recipe** is `DoughSave`: an ordinary recipe through `ingredientsFromLines` and
  `RecipeRepository.addRecipe`, the editor's own path, then the editor opens on it. No flour is
  assumed, so its macros are not set until someone costs it. `DoughSaveTest` checks every
  `dough-cases.json` case's recipe, and that the lines read back the table's grams under `de_DE`.
  `fixtures/dough-cases.json` and `.sha256` are the kit's bytes: copy both together, never edit.
- **`recipeWeightUnit`** (`SettingsStore`, "g"/"oz", grams by default) is the recipe editor's total
  weight and Dough's piece weight -- not the food log's `servingUnit`. An ounce is the kit's
  28.349523125 g. `RecipeWeightField` holds grams and the text apart, so switching converts
  through grams and grams to ounces to grams is exact; it never relabels.
- **Search** (`RecipeSearch`): title or any ingredient's raw text, case-insensitive substring,
  cleared whenever the Cook section changes.
- **Share and Print** on every recipe card and on Dough: Share is `ACTION_SEND` `text/plain`;
  Print is `TextPrintDocument` (a generalized copy of Coach Android's `PlanPrintoutDocument`) with
  the pure lines and pages in `data/TextPrintout.kt`. Neither records anything.
- **`cookDisplay` is the kit's `ShoppingAmountFormat.amount`**, which was ported from it and prints
  the same for every value; the shopping list calls `ShoppingAmountFormat.label` directly.

## The shopping list you can write on

Same spec, section 1, and plan Phase B (Task 12). The derived lines still come and go with the plan;
what the person adds stays until they remove it. The rules are `data/ShoppingAdditions.kt`, with no
view in them, pinned by `ShoppingAdditionsTest`.

- **Storage is `RecipeRepository`'s JSON files**, the existing pattern: `shopping_items.json`
  (`AddedShoppingItem {id, text, note?, addedAt}`) and `shopping_notes.json` (`ShoppingNote {key,
  text}`, a note on a derived line, keyed by `ShoppingListLine.key` as derived). A missing file is
  empty, so an older install opens with both empty and nothing else touched.
- **One list** (`ShoppingRows.merge`): derived and added lines sorted by lowercased name; on a tie the
  derived line first, then added lines by `addedAt`. An added line's tick is `added:<lowercase id>`
  in the same `shopping_checked.json`, so it never ticks a derived line of the same name. A derived
  line's note follows the line while the plan makes it and is hidden, never deleted, when it does
  not. An empty note deletes the note.
- **Clear ticks** (`clearTicks`) unticks everything and deletes the ticked added lines, with the
  footnote "Ticked items you added are removed." An added line also goes by swipe or its Remove
  button, taking its tick and note with it.
- **Add ingredients to the list** on every recipe card: a stepper from the recipe's servings, by 0.5,
  never under 0.5. `ShoppingList.forRecipe` and `build` share one private `aggregate`, so a recipe
  added at 2 servings reads exactly what the plan's list reads for a meal of it at 2. Each line's
  text is `ShoppingRows.addedItemText`, the kit's `ShoppingList.addedItemText` rule: with amounts,
  "name, amounts" plus any unparsed text after " + "; with no amounts, the name alone, so "salt to
  taste" is never written twice. Adding twice adds twice.
- **Scan** beside Add: the food log's ZXing scanner, read the way the food log reads a code
  (`ShoppingScan.lookup`): **remembered foods, then the bundled USDA database, then the 22 Road Food
  snacks** -- never Open Food Facts, which is a request. The first source to know the code answers. A
  code is read as the food log reads it (`Barcode.read`: check digit, leading zeros, UPC-E when the
  scanner says so); one that is not a retail barcode is looked for among the snacks only, by digits
  with leading zeros dropped, as it always was. A hit adds "{name}, {brand}" (the name alone when
  there is no brand); a miss says "Not in the offline food list. Type it instead." and adds nothing.
  The database is opened on `Dispatchers.IO`, since the first lookup copies it out of the app.
- **Share and Print** are the kit's `ShoppingListText`, in the screen's order, notes included, and
  grouped as the screen is (see "Aisles, Cook mode, tags and photo import"). Nothing here reaches a
  link.
- **Backup**: `data.shoppingItems` (`{id, text, note?, addedAt}`, epoch ms) and `data.shoppingNotes`
  (`{key, text}`), each omitted when empty. Restore merges items by id (case-insensitively, stored
  lowercase) and notes by key, this phone's copy winning; an older file never deletes anything; junk
  entries are skipped; a missing `addedAt` is the time of the restore. Ticks are still never backed
  up. `fixtures/shopping-text-cases.json` and `.sha256` are the kit's bytes: copy both, never edit.
- **An unparsed line reads once** (liftcore 1.12.1). Unparsed text equal to the line's own name,
  trimmed and in any case, is left out: the kit's `ShoppingListText` does it on Share and Print, and
  `ShoppingRows.addedItemText` does it here, so "1 tbsp olive oil" plus a bare "olive oil" adds
  "olive oil, 1 tbsp", as the list reads it. The fixture case `unparsed-line-reads-once` pins the first.

## Day totals in the meal plan

LIFT superproject spec `2026-11-30-plan-day-totals-design.md`. Under each day's heading in
Cook -> Plan, two secondary lines, or none:

```
1640 of 1748 kcal · from 3 of 4 meals
Protein 120 of 160 g · Carbs 150 of 167 g · Fat 55 of 49 g
```

- **The words and the maths are the kit's `PlanDayTotals`** (liftcore 1.13.0), checked against
  dugcanlift-kit's `plan-day-totals-cases.json` (copied with its `.sha256`; never edit either).
  Never a local copy. `data/PlanTotals.kt` only says which figures LIFT hands it, with no view in
  it; `PlanTotalsTest` pins the spec's six behaviors.
- **A meal's figures are its own snapshot, scaled** -- `PlannedMeal.scaledNutrition`, per gram times
  `amountGrams` for a meal planned by weight, otherwise per serving times `servings`, unrounded:
  LIFT iPhone's rule, and what logging it writes. The plan row's calories read the same property,
  so the row and the total cannot disagree.
- **A meal without macros is never zero.** No snapshot, or the all-zero "macros not set" shape
  (fiber does not count), is left out of the sums and counted in "from N of M meals". A day with no
  meal that has macros shows nothing.
- **The goal is `GoalStore`'s**, the one Home and the food log read, handed down from `AppTabs`.
  It is null until the calculator saves one (`goal_set`), so no placeholder ever shows; a goal of
  0 kcal is no goal. With none, the lines are totals only.
- **No color, no bar, no warning.** The lines wrap at a narrow width rather than cutting a number
  off. Nothing is stored and no link changes.

## Aisles, Cook mode, tags and photo import

LIFT superproject spec `2026-11-11-recipe-features-from-recime-design.md` (refreshed 2026-11-30) and
plan `2026-11-30-recime-features.md` (LIFT #5). The rules every build shares are the kit's (liftcore
1.14.0: `ShoppingAisle`, `CookMode`, `RecipeTags`, `PhotoRecipeText`, and `:liftocr`), pinned by
dugcanlift-kit's fixtures. Never a local copy of a table or a rule. The words are the approved ones,
as constants beside the screens, and tests pin them.

- **Aisles.** Each shopping row has an aisle, derived every time the list is built and never stored:
  a derived line's is `ShoppingList.aisleOf` (a can or jar unit on any ingredient behind it is Canned
  & jarred; otherwise the kit's matcher on the key, but only when some ingredient had a parsed item;
  else Other), an added line's `ShoppingAisle.ofAddedText` on its own text. `ShoppingRow.aisle` is the
  one place the screen, Share/Print and the watch read it. **Group by aisle** (`SettingsStore
  .shoppingGroupByAisle`, preferences key `shoppingGroupByAisle`, on by default, never backed up):
  headings in the kit's order, no empty aisle, each aisle keeping the list's own order. Share and
  Print pass `grouped: true` with one section per non-empty aisle when on, `grouped: false` when off.
  Grouping changes no number, tick or amount. `fixtures/aisles-cases.json` and `.sha256` are the kit's
  bytes, run through this app's own builder by `AisleFixtureTest`; copy both together, never edit.
- **Cook mode** (`CookModeScreen.kt`): **Cook** on every recipe card opens the recipe one step a
  page, Back and Next (Next stops at the last step), Ingredients in a sheet with a servings stepper by
  one from the recipe's own; numbers inside a step never scale. A recipe with no steps says so and
  offers Edit. The screen is held by the full-screen dialog's **own window**, so closing Cook mode
  never releases a live session's hold on the activity's window, and the flag lapses with the window
  when LIFT leaves the foreground.
- **Tags** are this app's own recipe record (`Recipe.tags`), the kit's `RecipeTags` rule: trimmed,
  one per spelling ignoring case, the first typed kept. The editor's field stops at 40 characters.
  The list's chip row (All, then most-used first) and the search narrow together; a chip whose last
  recipe went falls back to All. In a backup, `tags` on each recipe, omitted when empty, read
  leniently, **unioned** into a recipe already here (`restoreMissing`), never removed. Never in a
  link, a total, an amount or the shopping list. `RecipeTagsBackupTest` pins it.
- **Import from a photo**, beside Paste a recipe on a new recipe: the system photo picker (no
  permission, no camera button), up to four pictures, read on the phone by `:liftocr`'s
  `TesseractRecipeReader` (Tesseract4Android, `eng` fast data bundled), joined in picker order into
  the paste box, then the person's Read it and Save as before. `PhotoImport` is the state, with no
  view in it. The picture is never stored, backed up or sent. Every CPU type ships it -- the per-CPU
  splits' four ABIs and the universal APK -- so x86 Chromebooks keep the app (Doug, 2026-12-03,
  over the spec's ARM-only call 4). No `ndk { abiFilters }` anywhere: beside the splits AGP still
  builds the x86 APKs but strips x86 from the universal APK, the one the website links to
  (`PhotoImportTest.everyCpuTypeShipsPhotoImport`).

## Cook week tools: Fill my week, Move, Add all, Duplicate

LIFT superproject spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md` (items 19,
20, 30, 31) and its plan. The shared rules are the kit's (liftcore 1.15.0: `FillWeek`, `CopyName`),
pinned by dugcanlift-kit's `fill-week-cases.json` and `copy-name-cases.json` (copied with their
`.sha256`; never edit or regenerate either). LIFT's rules, with no view in them, are
`data/FillWeekInput.kt` and `data/CookWeekTools.kt`; the words are the spec's, as constants there.

- **Fill my week** (Cook -> Plan) hands the kit the figures day totals read: a planned meal's own
  scaled snapshot, a recipe's per-serving macros, `GoalStore`'s goal, today plus six. Disabled with
  "Fill my week needs your goal. Set one first." or "None of your recipes has macros yet." The
  review (`FillWeekReview`) is a value: Suggest, servings, Change (the plan's own picker, grams
  included), Remove, Back and Cancel write nothing; "Add N meals to the plan" books what stands in
  one write (`RecipeRepository.planAll`), built by `PlannedMeal.of`, the function `plan` books with,
  so a suggestion's day lines are the booked day's. **It ranks recipes and grades nothing**: no
  "best", "match", percentage or color, which `FillWeekTest` checks on every string. The meals to
  fill are `SettingsStore.fillWeekSlots` (`fillWeekSlots`), this phone only, never backed up.
- **Move** on every unlogged planned meal (a logged one is in the food log on its day: no Move, no
  drag), a dialog over the shown days and four meals, and a long-press drag (`PlanDrag.kt`: the id
  only, under `PlanMove.DRAG_LABEL`, flags 0 so it never leaves the app) onto any slot, outlined in
  the accent. Only `date` and `meal` change; onto its own slot is nothing; onto an occupied slot it
  goes beside. TalkBack hears "Moved Turkey chili to Tuesday, dinner." `MoveWithoutDraggingTest`
  moves one through the dialog alone, a Compose test under Robolectric -- which is why unit tests
  merge the app's resources (`isIncludeAndroidResources`) and run under a plain `Application`
  (`robolectric.properties`): `LiftApplication`'s MapLibre guard needs native code.
- **Add all to the list** under a tag chip (a tag is the collection; nothing new is stored): the
  recipes shown (chip and search, `RecipeSearch.shown`), each at its own servings by 0.5, through
  one `ShoppingList.forPortions` aggregate as added lines. Never merged with what is on the list.
- **Duplicate** on every recipe card (saved at once, the editor opens; Cancel keeps it) and every
  routine card (named first, since a LIFT routine cannot be renamed; a named folder's copy takes a
  turn in its rotation and says so). A copy is every field under a new id, name and time, exercises
  under new ids with their sides, groups and kinds -- plain fields here, nothing to re-key. Planned
  meals, the shopping list, bookings and history are not copied. No backup or link change.

## Send to LIFT: recipes from the browser

The kit's bookmarklet (`dugcanlift-kit/bookmarklet/README.md` -- read it; its "Rules every build
follows" bind this build) runs on a recipe page the person already has open and opens
`dugcanliftlift://recipe#r1…`, LIFT iPhone's own scheme, with the page's address and its raw
`ld+json` blocks in the fragment. Nothing here requests the page.

- **`data/RecipeLink.kt` is a port of the kit's `recipe-link.mjs`**, refusal for refusal
  (raw deflate through `Inflater(true)`, base64url, the 512 KiB cap checked as bytes come out).
  `RecipeLinkTest` checks it against `fixtures/recipe-link.txt` / `recipe-link-expected.json`,
  the kit's pair, copied unchanged: never regenerate them from Kotlin.
- **The blocks go to the kit's `RecipeJsonLd`**, the first one holding a recipe wins. Never a
  second JSON-LD reader here.
- **It opens Cook's own editor, filled**, under the note "From {site}. Check it, then Save.":
  name, the page's yield (none stated leaves Servings empty and Save waits for it -- never guessed), ingredient lines as
  raw text for the parser, steps, and the page's nutrition, flagged estimated. Nothing is costed.
  The address is `Recipe.sourceUrl`, BACKUP-FORMAT's `sourceUrl`. **Nothing is saved until Save.**
  A link that will not decode, or holds no recipe, shows a plain message and fills nothing.
- **Its own intent filter** (VIEW, DEFAULT, BROWSABLE, `dugcanliftlift`, host `recipe`), never
  inside the `autoVerify` https one. `RecipeLinkPrompt` reads it once by `PlanLinkPrompt`'s rule
  (shared as `LinkPrompt`), and a recipe link never reaches the plan prompt.
- **Cook offers it**: "Send recipes from your browser" beside "Paste a recipe", the `liftApp`
  string from `assets/bookmarklets.json`, a Copy button and Chrome's steps. That file and
  `bookmarklets.sha256` are the kit's bytes, pinned by `RecipeLinkTest` as `recipes.json` is: copy
  both from `dugcanlift-kit/bookmarklet/` together and never edit either here.
- **The words are shared by every build**, with {App} = LIFT, and pinned by
  `BookmarkletCopyTest` and `RecipeLinkIntentTest`: change them in every build or in none. Android
  has no Safari line and none of the web-only lines.

## The run outlives its screen

A run ends only on Cancel (confirmed) or Finish. Leaving the recording screen (app-bar **Back to Train**,
the system Back gesture), switching tabs, rotating and backgrounding never stop it. Train's
`Recording · Run|Walk|Hike` card (`LiveRunCard`, in Last route's place) shows whenever the tracker records, with
**Open** and **Finish**; `RecordingScreenState` decides which face shows and disables Run/Walk/Hike while one
records. The card and the screen read one function, `LiveRunStats` (no fix: `0:00`, `0.00 mi`, `—`; pace only from
10 m). `RecordingFinisher.finish` is the only Finish: the tracker hands the run over once
(`LocationTracker.takeRecording`), so a second call returns null and is ignored. `liveExtras` is plan 3's empty slot.
Switching tabs while the full recording screen is up returns to Train showing the live card
(Open / Finish) and the run keeps recording; Cancel now always asks "Discard this run?" (the
confirmation moved there from the system Back gesture, which now just leaves the screen).

## Recording a route needs no background location

The manifest does **not** declare `ACCESS_BACKGROUND_LOCATION`, and nothing asks
for "Allow all the time". Play requires a declaration form and a video for that
permission and often rejects it; this app does not need it. A recording keeps
going with the screen locked or another app open because the Start tap
(`OutdoorRecordingScreen.kt`) calls `LocationTracker.start`, which starts
`LocationRecordingService` — `foregroundServiceType="location"`, passed again to
`startForeground` on API 29+ — while the app is visible. A location foreground
service started from the foreground keeps "while in use" access for as long as
it runs.

The condition is the whole rule: **start a recording only while the app is on
screen.** A start from a broadcast, a notification action, a widget or a restart
after process death would get no location, and the fix is not to declare
background location. The permission flow is fine location (coarse alone does
not unlock Start) plus `POST_NOTIFICATIONS` in one dialog, then Start.
`LocationPermissionsManifestTest` pins the manifest; the manifest is a declared
input of the unit test task, so a manifest-only change reruns it.

Checked on the `dcl_pixel` emulator (API 36): the location dialog offers only
"While using the app"; after Start, with `geo fix` points fed every few seconds,
Home then `KEYCODE_SLEEP` for 60 s, `dumpsys location` showed the GPS
registration still delivering (18 to 31 fixes while asleep) and the live
distance went from 0.06 to 0.28 mi, the route drawn unbroken.

## Barcodes

A scanned or typed barcode is answered on the phone, never sent: remembered foods first
(`RememberedFoodStore`), then USDA's branded foods (`BrandedFoods`), then the per-100 g form,
which remembers it (`BarcodeLookup`). **A name is searched on the phone too** (`NameSearch`,
`BrandedFoods.search`), and on Open Food Facts (`FoodSearch.kt`) as before; the two are additive,
and whether to drop the Open Food Facts request is Doug's call, not made here. The database's own
`search` table is FTS5, which Android's SQLite does not have, so the phone search is `LIKE`.

- **Name search rules** (`NameSearch`, no Android in it; `NameSearchTest`): every typed word must be in
  the name or the brand (any order, ASCII case-insensitive, diacritics are not folded). Words split
  on spaces and commas, edge punctuation trimmed, at most 8; `%`, `_` and `\` are escaped so they are
  literal. Nothing is searched unless one word has two characters or more, so `""`, `"a"` and `"%"`
  find nothing rather than the database. Ranked: the name starting with everything typed, then with
  the first word, then the rest, each by shorter name; at most 25 in all. **Foods the person
  remembered rank first** (found the same way in memory) and the database does not repeat a code
  they hold. It scans 400,000 rows (about a quarter of a second on a laptop), so
  `FoodSearchPanel` runs it on `Dispatchers.IO`, shows the phone's hits as soon as they are ready, then
  Open Food Facts' under them. A hit logs exactly like its barcode: `NameHit` carries the same name
  rule ("name (brand)"), per-100 g or per-100 ml figures, serving and source line, and opens the same
  amount dialog (a remembered food's Edit and Forget included). The phone search sends nothing
  anywhere; Open Food Facts still gets the typed words, as before.
- **The reading rules and the wording are shared with LIFT iPhone** (LIFT superproject,
  `2026-10-11-lift-ios-barcode-scanner-design.md`). `fixtures/barcodes.json` is the kit's bytes.
- **The database is never committed.** `app/branded-foods.json` is dugcanlift-kit's manifest,
  verbatim; `fetchBrandedFoods` downloads the release it names and checks both hashes. A refresh
  is copying the new manifest over, never editing it.
- It is copied to `noBackupFilesDir` on first use (about 47 MB), renamed into place only when
  whole, so no backup or phone transfer takes it and a half copy is never read.
- **A drink is per 100 ml**: asked in ml or fl oz, and logged with `amountMl` (BACKUP-FORMAT
  `food[].amountMl`): a number above 0, **milliliters always** whatever the person sees (fl oz is
  display, 29.5735295625 ml each), `servings` 1, the figures the totals for that volume, never set
  beside `amountGrams`, omitted (never `0` or `null`) otherwise. It is read strictly (a JSON number
  above 0, and not beside a weight; text, zero and negatives are no volume).
- **A drink's amount can be corrected** in the log's Edit (`FoodEntryEdit.perMilliliter`): the same
  rescale by new over old as a weighed entry, from the typed basis so it never drifts; the unit chips
  say Milliliters / Fluid ounces. **A drink logged before the field has none and stays as it was** (a
  servings entry, "Cola, 355 ml" in its name only). **The name's amount tail follows a corrected
  amount** (`FoodEntryEdit.titled`), for drinks and weighed entries alike: a drink ending ", 355 ml"
  or ", 12 fl oz", or a weighed food ending ", 40 g" or ", 1.4 oz", is rewritten to the new amount in
  the unit the person sees, only when the amount actually changed, and only for a tail that states the
  amount the entry held (so a product's size, "Bar, 60 g" eaten as 30 g, is left), in that kind's units, so a name the person wrote, or an untouched save, comes back as it was. The tail
  is also the only place a share link to a coach carries the amount. A *remembered food* is still per 100 g, so
  a drink offered from a barcode or a name has no Edit/remember form.
- Remembered foods are `data.rememberedBarcodes` in backups (coach/BACKUP-FORMAT.md) and are
  never in a coach's link.

## Releases

A pushed `v*` tag runs `.github/workflows/release.yml`. Tests and lint run on a
GitHub-hosted runner; the `sign` job then waits for approval on the `release`
environment and runs on the self-hosted signer, where the keystore lives. It
builds `:app:assembleRelease`, then `:app:bundleRelease` in a second Gradle
run, with the one signing config, and publishes both to the tag's GitHub
Release. **They cannot be one run**: AGP will not split APKs beside R8's
resource shrinking in an App Bundle (issuetracker 402800800), so a run that
names a bundle task turns the APK splits off (`app/build.gradle.kts`, which
refuses both in one run). CI builds both, unsigned, on every pull request.

The two files:

- **`lift-android.apk`** — the sideload download the website links to. Keep its
  name; checked with `apksigner verify --print-certs`.
- **`lift-android.aab`** — the App Bundle for Google Play, which accepts only
  `.aab`. An AAB has a JAR signature that `apksigner` does not read, so it is
  checked with `jarsigner -verify -strict` (only exit bit 4, "self-signed", is
  allowed) and `keytool -printcert -jarfile` (exactly one signer).

Both must carry `RELEASE_CERT_SHA256` or nothing is published, and `SHA256SUMS`
lists both files. Locally, with no `keystore.properties`,
`./gradlew :app:bundleRelease` builds an unsigned bundle.

**The release is shrunk** (`optimization { enable = true }`, R8; Doug, 2026-12-03). It took the
arm64 APK from 34.5 MB to 24.3 MB, where native code (MapLibre,
Tesseract) is most of what is left. The app reads and writes JSON with `org.json` by hand, so R8 has no
reflection to break; Tesseract4Android ships no keep rules, but its native methods bind by name and
R8's default rules keep `native` methods, and its one callback, `onProgressValues`, survives too.
Debug builds are not shrunk, so CI's tests never run R8 code: a library that reads a class by name,
or JSON by reflection, needs its keep rule checked on a release build. Checked on an emulator on
2026-12-03: 3,000 monkey events without a crash, and Import from a photo reading a page in full.
A release's stack traces are renamed; `app/build/outputs/mapping/release/mapping.txt` from the same
build reads them.

## Uploading to Google Play

```bash
gh release download v1.9 -p lift-android.aab
fastlane android upload aab:lift-android.aab            # internal testing, as a draft
fastlane android upload aab:lift-android.aab track:alpha # closed testing
```

`fastlane/Fastfile`'s one lane runs `supply` with the signed bundle from the
tag's GitHub Release (it never builds or signs) and everything under
`fastlane/metadata/android`: title, descriptions, graphics, screenshots, and
`changelogs/<versionCode>.txt`, which it refuses to go without. Options:
`track:internal|alpha|beta` (alpha is closed testing), `status:draft|completed`,
`validate:true` to have Play check the upload without committing it.
**Production is refused**; promote a tested release in Play Console. A release
arrives as a draft and is rolled out by hand there.

- **The key is never in this repo.** `fastlane/Appfile` reads the service
  account's JSON key from `PLAY_JSON_KEY_PATH`, falling back to
  `~/keystores/play-publisher.json`; `*.json` under `fastlane/` is gitignored.
  The service account needs release permission for this app under Play Console's
  Users and permissions.
- **The very first upload of a brand-new app goes through the browser.** The
  Publishing API refuses an app that has never had a release, so the first AAB is
  uploaded by hand in Play Console. Then `fastlane android upload listing_only:true`
  sends the text and graphics without a bundle (that versionCode is already
  taken), and every later version goes up with its `aab:`. Until the first
  release is published, Play also accepts only `status:draft`, which is why
  draft is the default.
- **Store screenshots**: phone shots are 1080×1920, no alpha, captioned and
  framed like the rest of the set, at most eight, numbered in carousel order with
  no gaps; renumber the set when inserting. Tablet shots are raw captures, 7-inch
  at `wm size 1080x1920` / `wm density 216` and 10-inch at `2560x1440` / `320`.

## Large screens

Layout follows the **window's width**, never the device: Material 3's classes,
compact < 600 dp, medium 600–840, expanded ≥ 840 (`ui/adaptive/WindowLayout.kt`).
`ProvideWindowLayout` measures the window once in `MainActivity` and provides
`LocalWindowWidth`; every decision is a plain function on `AdaptiveLayout`, pinned
by `WindowLayoutTest`. Put a new width rule there, not in a composable.

- **Compact is the phone app, unchanged**: tabs along the top, one column
  everywhere. Every split answers "one column" below 600 dp of *content* width, and
  the compact branches emit the same cards with the same spacers as before, so a
  phone is pixel-identical to main. Check a change there against main's
  screenshots, not "looks fine".
- **Medium and expanded**: a `NavigationRail` replaces the `TabRow`. The rail and the
  tab row are the only conditional parts of `AppTabs`' tree, so crossing 600 dp
  re-lays the open screen out rather than rebuilding it.
- **Pages measure their pane** (`MeasuredPane`), never `LocalConfiguration`: with a
  rail, the screen's width is wrong. A page caps at `MAX_CONTENT_DP` (1200) by
  widening its side gutter (`sideGutter`), which is 16 dp — the phone's — below
  that. Forms that stand alone (the calculator) cap at `READABLE_DP`; dialogs are
  already capped by `AlertDialog`.
- What goes multi-column, matching LIFT iOS: Home's cards in two masonry columns;
  Food's totals and add/edit forms beside the meal list; Train's lifting beside
  Outdoor, with Last route (map larger) beside Personal bests below and routines as
  a card grid; Cook recipes as a card grid, the plan as two days a row and the
  whole week in seven columns from 1000 dp, shopping in two columns read downwards;
  Road Food's chains as a card grid and a chain's ranked list beside its ordering rules.
  Two panes need two 320 dp panes (656 dp of content), so a tablet in portrait
  splits and an unfolded foldable in portrait (≈560 dp of content) does not.
- Recording and reviewing a route (`RouteScreenLayout`) put the square map beside
  the numbers from a 600 dp pane: in landscape a window-wide square would push the
  Finish button off the screen, and those screens do not scroll.
- Rotation, resizing and folding do not recreate the activity (`configChanges`
  includes `smallestScreenSize`); the activity is no longer portrait-locked (the
  barcode scanner still is). A theme or density change still recreates it, so the
  state someone is typing into is `rememberSaveable`: the day shown, open panels
  and editors (by id), and form fields as strings.
- Folds are not avoided: nothing reads `FoldingFeature`. Only a half-open book
  posture separates the window, and no LIFT screen is a list/detail split to move
  onto the hinge.
- Rail icons are drawn in `AdaptiveComponents.kt`; do not add material-icons for four
  glyphs. The dumbbell and pot are Coach Android's.

To check on the one phone AVD: `adb shell wm size 2560x1600 && adb shell wm density
320` (tablet landscape), `1600x2560` (portrait), `1767x2208` / `2208x1767` at 420
(foldable inner, portrait and landscape), then **always** `wm size reset` and
`wm density reset`.

## Health Connect consent

Health Connect asks for a prominent in-app disclosure before its permission
sheet, and allows its data to reach a third party only with explicit consent.

- **Nothing opens the steps permission sheet on its own.** The Steps card on
  Home explains what LIFT reads and why (`StepsAccessExplanation`) and its
  button is what asks. The first-launch auto-prompt is gone; do not bring it
  back.
- **Steps go to a coach only when `CoachStore.sendSteps` is on**, off by
  default. `CoachShare.buildSharePayload` and `weekSummary` enforce it whatever a
  caller passes, and the card does not even read step history while it is off.
- **The Coach card says what the email includes before Send**
  (`CoachShare.includedSummary`), from the same stores and choices the encoder
  reads. A new field in the payload needs a line there too.
  `CoachShareStepsTest` pins both rules.
- `PermissionsRationaleActivity` (and its Android 14 `VIEW_PERMISSION_USAGE`
  alias) opens the privacy policy the Play listing names;
  `HealthConnectRationaleManifestTest` pins the manifest side.

## LIFT Link (the Wear OS watch)

A direct Bluetooth LE channel to the LIFT Wear OS app. It exists because the
Wearable Data Layer needs Google Play Services on both ends, this app carries
none by policy, and the Wear app has no internet permission at all. The
specification is `docs/LINK-PROTOCOL.md` in `dugcanlift-lift-watch`; read it
before changing anything here.

- **`:link` is shared source, not ours alone.** It is a byte-identical copy of
  `dugcanlift-lift-watch`'s `android/liftkit/.../liftkit/link/` package, which
  is canonical — change it there and copy it here, never only here. Both repos
  carry `LinkWireFixtureTest` and the same `fixtures/link-wire.txt`, so a copy
  that drifts fails in its own repo. **Never regenerate that fixture to make a
  test pass**: a changed byte is a `LinkProtocol.VERSION` bump, made in both
  repos together. The long-term home is `dugcanlift-kit-android`'s `:liftcore`.
  `:link` is pure JVM with no dependencies — no Android, no JSON library —
  and `./gradlew :link:test` runs it (CI runs it too).
- **The phone is the central; the watch advertises.** The phone scans once, to
  pair, and afterwards connects to the remembered address with `autoConnect`.
  `MainActivity.onStart` arms that pending connection; it is a no-op for anyone
  who never paired, and it never asks for a permission. Asking is the Watch
  card's job, and only after it has said what crosses the link.
- **Bonding is required.** The watch's characteristics are encrypted, and it
  refuses an unbonded device again in its own code. The first protected write
  fails with an authentication error and pairing starts; Android often does not
  retry it, so `WatchLinkTransport.onBonded` does.
- **The six-digit code is computed on both ends, never sent**, from the two
  handshake nonces. Both users confirm, in either order.
- **Version 2 carries the coach's sides, and still speaks version 1.**
  `eachSide` on a plan exercise and a named `side` on a prescribed set, as two
  presence bits in masks version 1 already reserved — so a plan with no sides
  encodes to exactly version 1's bytes and the fixture's `plan` line did not
  move. Two things keep an un-updated peer working: frames go out at the
  **negotiated** version (`LinkCodec.version`, raised in `apply` *after* the
  handshake's own frames are written, so a HELLO is always legible), and
  `LinkSession.pushPlan` strips the sides when the link settled on version 1.
  Losing a label costs a lifter a letter beside a number; losing the frame costs
  them the workout.
- **Version 3 carries the coach's set types, and still speaks 1 and 2.** A
  superset or circuit `group` on a plan exercise (`WatchPlanMapper` sends
  `RoutineExercise.group`) and a drop or rest-pause `kind` on a prescribed set
  (a coach's row's own `kind`, or a routine of your own's `setKind(i)`), as two
  more presence bits in reserved masks — so a plan with no set types is exactly
  version 2's bytes. `LinkSession.pushPlan` strips them below version 3, as it
  strips sides below 2. The link's encoder writes groups as adjacency runs
  (a group of one writes nothing) and never writes a kind on an exercise's
  first set. Heart rate per set, drafted as "version 3" in the LIFT
  superproject's build plan before this existed, became version 4.
- **Version 4 carries heart rate from the watch, and still speaks 1 to 3.** The
  highest bpm the watch measured around a logged set (logged-set mask bit
  `0x40`, one byte) and the session's average and maximum (a trailer a session
  with no heart rate never writes), so a session with none is exactly version
  3's bytes. `LinkSession.finishSession` strips both below version 4, so a
  version-3 phone still gets the whole session. The window rule is the watch's
  (`HeartRatePerSet` in its `liftkit`); this phone stores what arrives as
  `WorkoutSet.maxBpm` and `WorkoutSession.averageBpm` / `maxBpm`, each omitted
  when not measured, under the same names in the backup (JSON files, no
  schema; an older file reads with none). **No phone reads heart rate**, and it
  is **shown, never graded**: "max 142 bpm" muted on the set row and "Heart
  rate: average 118 · max 156 bpm" on the session card (`HeartRateLines`, the
  words every build uses), with no zone, color, threshold, chart, trend or
  percentage of a maximum. It never reaches a coach (SHARE-FORMAT carries
  none), LIFT web or a CSV export; `HeartRatePerSetTest` pins all of it.
  `WatchPlanMapper.fingerprint` hashes heart rate only when present, so a
  session stored before this still matches its stored hash.
- **`WatchPlanMapper` sends a routine's `prescribed` rows when it has them**,
  and only falls back to the flattened `target*` fields when it does not.
  Before version 2 it always flattened, so a coach's "3 x 8 each side" reached
  the watch as three ordinary sets with no sides — half the work asked for — and
  a ramp reached it as one number three times. `WatchPlanSidesTest` pins both.
  Duration and distance still have nowhere to go: the wire's prescription
  carries neither, so a conditioning row arrives as a set with no numbers.
- **Pounds here, kilograms on the wire, whole grams in the bytes.** The only
  conversion is `WatchPlanMapper` (`KG_PER_LB = 0.45359237`, exact). Weights
  coming back are rounded to the hundredth of a pound, because whole grams turn
  185 lb into 185.0009. `WatchPlanMapperTest` pins it through the real codec.
- **Blank stays blank.** A routine with no target weight sends no weight; a
  value the wire cannot carry (reps 0, RPE 11) is sent as absent, never clamped.
  The payloads use presence bits precisely so a blank can never arrive as zero.
  Routines have no rest time, so none is sent, and absent means "the watch's own
  default", not zero rest.
- **A finished session reconciles; it does not just overwrite.**
  `WatchPlanMapper.reconcile`: never seen → insert; same revision → idempotent;
  older → ignored; newer → accepted **only if the phone's copy is exactly what
  was stored**. A session the lifter edited or deleted here is left alone — the
  watch never silently overwrites a newer phone edit, and a deletion is not
  undone because a wrist remembered it. The comparison is
  `WatchPlanMapper.fingerprint`, not `hashCode()`: enums hash by identity, which
  changes every launch.
- **Streamed sets (`SET_LOGGED`) are shown, not stored.** `SESSION_FINISHED` is
  the source of truth.
- **Version 6 carries the shopping list, and still speaks 1 to 5.** `SHOPPING_LIST_PUSHED` (`0x14`,
  phone to watch) and `SHOPPING_TICK` (`0x24`, watch to phone); no earlier payload moved a byte. The
  rules are `watchlink/ShoppingWatchSync.kt`, with no Bluetooth in them: the list is the rows Cook ->
  Shopping shows (`ShoppingWatchSync.rows`, which the screen calls too), derived and added, **always
  grouped by aisle** on the watch whatever the phone's switch says; a line's `key` is its tick key
  (`added:<lowercase id>` for an added line), `amounts` the text the row shows under the name, and
  its note travels. `ShoppingWatchFeed` sends it on every settle, on any change between settles
  (recipes, plan, ticks, added lines, notes, and the day turning over at midnight), and after a tick
  that was not applied, so the watch's own optimistic tick is put right. **A watch tick is the
  person's own tick** (`RecipeRepository.setChecked`), applied only when newer than this phone's own
  last change to that key, kept in `shopping_tick_times.json` (pruned to the list's keys, never
  backed up); a tick for a key no longer listed is dropped, and a key the link cut to 80 bytes is
  matched through `ShoppingSnapshot.cap`. Below version 6 nothing is sent (`pushShoppingList` returns
  null). `ShoppingWatchSyncTest` pins it.
- **Not in `BackupStore`.** A Bluetooth pairing belongs to this phone and that
  watch; restoring it elsewhere would remember a bond the new phone lacks.
- `WatchLinkManifestTest` pins `neverForLocation` on the scan, no
  `BLUETOOTH_ADVERTISE`, the legacy pair capped at API 30, BLE optional, and no
  background location.
- **Proven by tests, not by radios.** Nothing here has run between two real
  devices yet. The watch repo's `DEVICE-TESTING.md` lists what a real phone and
  watch still have to show.

## Street maps

A run's route is drawn over streets the person downloaded, by `:liftmap`'s `RouteMap`
(MapLibre, from a single MBTiles file in `filesDir/liftmap/`), and falls back to the app's own
`RoutePolylineCanvas` where no downloaded area covers the route. Four screens use it:
the recording screen, the review screen (`interactive = true`), Train's Last route card and Train's live
recording card.
**`RoutePolylineCanvas` is only ever a `RouteMap` fallback** -- `MapNoNetworkTest` fails a call
outside one.

- **Viewing a map sends nothing.** The only request is the download the person starts from the
  Maps card on Home (`MapsSettingsCard`, the kit's `MapsCard`), and it lives inside the kit.
  `LiftApplication` installs `MapNetworkGuard` at launch. `MapNoNetworkTest` fails on
  `openfreemap`, `fromUri(` or `org.maplibre.android.offline` anywhere under `app/src/main`,
  and on a second `HttpURLConnection` user besides `FoodSearch.kt`.
- **No new permission.** `:liftmap` declares none; MapLibre merges in `ACCESS_NETWORK_STATE` and
  `ACCESS_WIFI_STATE`, which the manifest removes (`tools:node="remove"`).
  `PermissionsPinTest`'s expected list did not change and must not.
- **Downloaded streets are not backed up** (`liftmap/` is excluded in both XML rule files); they
  are a download, not a log.
- **"Around here" never prompts.** It reads the last known fix only when location is already
  granted; otherwise the row is absent.
- **Licences**: MapLibre Native (BSD-2), Noto Sans (OFL 1.1) and the OpenStreetMap / OpenFreeMap
  credit are in `NOTICE`. Every map also shows the credit in its corner (the kit's).

## Bluetooth heart rate devices

A run's heart rate can come from a Bluetooth strap (service 0x180D) the person **added** from the
scan list in Home's Heart rate card. `data/HeartRateBluetooth.kt` holds every rule as plain Kotlin
(scan list, in-range in added order, reconnect backoff 0 / 2 s / 5 s, radio-state copy, shared scan
demand) and `HeartRateBluetoothTest` pins them; `HeartRateCentral` is the thin radio shell and is
**unproven on hardware**. Rules a change must not break:

- **One `HeartRateCentral`** (`HeartRateCentral.get(context)`), shared by a run and the add sheet.
  Creating it makes no scanner, no GATT and no receiver; the permission prompt belongs to the sheet
  (the central never asks). `HeartRateCentralTest` scans the source so nothing else constructs one.
- **Never connect a device nobody added.** `connect(address, allowed)` refuses an address not in the
  added list, and connects by `getRemoteDevice(address)`, never from a scan result.
- **A dropped source is reconnected, never swapped**: the same address only, at once after a drop, 2 s
  then 5 s after a failed connect; `disconnect()` ends it and lets the callback go.
- **Main-confined**: every public mutator hops to the main thread when called from another, so a
  service or view model may call it from anywhere. One radio scan outlives its last holder by 2 s
  (`LINGER_MS`) so a rotation does not restart it against Android's five-starts-in-30-s limit.
- The radio's state is a `StateFlow` (`HeartRateRadioState`), so the sheet says why it is empty
  instead of "Looking" for ever, including a scan the system refused (`ScanFailed`). Tracked and shown, never targeted.
- No new permission and no `connectedDevice` foreground service type: the recording's location
  service keeps the process alive (`HeartRateManifestTest`).

## A run's heart rate and VO2 max

`RunHeartRateController` (owned by `LocationTracker`, which tells it when a run starts and stops, so a
Discard that only calls `stop()` still lets the strap go) picks the run's **one** source once, at
start: `inRange(added)` for 3 s, `HeartRateSourcePicker.pick`, and **only the picker's output is
connected**. A pick that finishes after the run ended or began finishing connects nothing; a strap
that appears later is not used live (Health Connect fills the summary after the run); a source that
goes quiet shows a dash after 10 s and is reconnected by the radio, never swapped. The watch is a
source too, with its own rules below. The rules are in
`data/RunHeartRatePipeline.kt` (plain Kotlin) and pinned by `RunHeartRatePipelineTest`,
`RunHeartRateControllerTest`, `RecordingFinisherTest`.

- **Finish** (`RecordingFinisher.finish(context, ...)`): snapshots the route and end time at the tap,
  asks Health Connect only when no live source spoke and the setting is not Off (10 s timeout), then takes
  the run from the tracker (`takeRecording(startedAt)`: only *that* run) and saves once under
  `NonCancellable`. A second Finish is a no-op; a Discard while it waits wins; a save that throws puts
  the run back to recording (`LocationTracker.resume`) and rethrows.
- **The review re-asks** Health Connect once per appearance for a run with no figures that ended under
  7 days ago, and writes through `OutdoorActivityRepository.fillHeartRate`, which merges into the
  stored run and refuses a deleted run or one that has figures.
- **VO2 max is read for display, never stored**, once per appearance (`rememberVO2MaxLine`): the
  live card the newest estimate, a finished run the newest on or before its end. It is not gated by
  the heart rate Off setting.
- `READ_HEART_RATE` and `READ_VO2_MAX` are asked for only from the Heart rate card's button
  (`HeartRateAccessOffer`), after its footer explains them; the Steps button still asks for steps.

## The watch as a heart rate source

The Wear OS watch can be a run's source over LIFT Link **version 5** (`RUN_HR_START` / `RUN_HR_STOP`
from the phone, empty; `RUN_HR` back with bpm and the watch's time). `RunHeartRateController` drives
it through `WatchHeartRateLink`; the rules are `watchlink/WatchRunHeartRate.kt`
(`WatchHeartRateRules`), pinned by `RunHeartRateWatchTest` and `WatchLinkHeartRateTest`.

- **Gated on the negotiated link**: the watch is offered only while the link is READY and settled at
  version 5 or later at the moment the run starts. A v4 watch has never heard of any of it.
- **Keepalive**: the run asks again every 60 s (`KEEPALIVE_MS`; the watch ends a run it has not heard
  about for five minutes) and the link re-asks on every READY after a reconnect. A dropped link just
  stops the readings and the number goes to a dash at 10 s. One `STOP` goes out at the run's end
  (Finish, Discard or the next run starting); a second is ignored.
- **The settings row** comes from `WatchLinkStore.pairedLinkVersion` (the version the link last
  settled on, so it shows while the watch is out of range): paired and at 5 or later, else no row. A
  `Watch` setting resets to Automatic when the watch is forgotten or last linked below 5, so a radio
  button is always selected.
- **Clock clamp**: a reading is stamped with the watch's own time, clamped to between 1 s before its
  arrival and now, so a watch clock behind or ahead of the phone's never makes every reading stale or
  future.
- **300 bpm cap**: a watch reading above 300 is dropped (`MAX_PLAUSIBLE_BPM`; a `u16` can say 65,535).
  Straps are not capped here.
- **Names**: the stored source name is the watch's own name, or **"Wear OS watch"** when it has none
  (`FALLBACK_NAME`, the words the scan already used). A request that cannot be sent leaves the run with
  no live source (Health Connect fills the summary), never a strap in its place.
