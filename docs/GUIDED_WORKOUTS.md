# Guided workouts and assistant summaries

## Try the Android build

Use the separate ZnyprFit Debug install for device testing. It has its own local database. Back up the source app before testing. If you need history, restore a copy only inside the debug app after checking its existing contents. Restore replaces that install's data.

1. Choose a goal in Progress if you want weekly ranges. Start a category from Today. Use the menu below Start for categories, repeats and saved templates.
2. Tap Coach, swipe the exercise name, or use Machine busy. The search box accepts an exercise or primary muscle. Use exercise only replaces an unused final exercise or adds a block. Clear or log unfinished input first.
3. Tap Start set before lifting. End can be tapped before typing the result. Enter reps × weight and tap Next. If the result is already filled, End commits it. Cancel discards the timing only. Quick logging without Start remains available.
4. Long-press the saved set for measured work and rest. For quick logs the interval between entries includes work. The workout timer and optional rest countdown are separate.
5. Check Exercise, Workout, Week and Plan in Coach. Tap a region for its estimate. Plan previews additional working sets for the selected exercise. It does not record sets. The 3D option uses an illustrative surface built from the same front and rear atlas for both shapes.
6. Leave after your last set. The session ends automatically after an hour idle or when you start another workout. If the app is closed, it checks on return. End now is optional for an immediate summary.
7. Verify backgrounding, reopening, typed corrections, set deletion and undo, then finish and inspect Progress. Check large text and a small display before a public rollout.

## Navigation checks

- Open Settings from Today, History or Progress without scrolling. Check both themes and verify the active workout bar still resumes the editor.
- Open Data, then return to All settings. On a fresh install, Backup & restore opens Data directly.
- In History, tap Unfinished, narrow by category and tap Select. Select all should select only matches and change to Select none. Cancel should retain filters. Tap All to reset category and completion filters.
- The assistant summary follows the History completion rule. It includes older records with stored set rows and excludes unfinished drafts. Review unfinished sessions before marking them finished.

## Data flow

The editor keeps each measured start, end and preceding rest in optional trailing columns of the note's row metadata, in milliseconds. Ordinary rows retain the original two-column format. The app backup includes row metadata. CSV does not preserve all timing details. Legacy set clocks are corrected on subsequent parsing and saving. Existing stored rows are not rewritten in bulk.

## Equipment and suggestions

The coach reads up to 120 earlier workouts with stored sets and keeps up to eight comparable sessions per setup. It uses stored units, equipment, brand, grip or angle when recognised, and one-sided versus two-sided work. If the parsed sets and stored weights disagree, it skips the session. A bare exercise name cannot tell which physical machine is available. Choose the labelled setup from Coach when changing machines.

The suggested movement reflects exercise order in your category, already logged movements and optional weekly targets. Tap the suggested name to use it. Tap a suggested set to fill the entry, or Why? for the reasoning. Check the load before lifting. The first suggestion is a working set. Warm-up suggestions depend on the selected goal.

The coach checks comparable working sets and today's rep changes. Three comparable sessions with no gain in total reps can surface an alternative. This is a prompt to experiment. It cannot determine the cause or how close a set was to failure. Optional Easy, Steady and Hard labels in Coach are saved with the set. Tap the same choice to remove it. Historical labels are kept in full backups.

## Changing a cable attachment

Choose Triceps Pushdown, Lat Pulldown, Cable Row, Face Pull, Biceps Curl or Overhead Triceps Extension. Tap **Attachment** or the current attachment next to Coach while resting. Swipe the drawing or use Prev and Next, then confirm with Use. The options depend on the movement. Choosing an attachment for a generic curl or overhead extension specifies a cable setup.

The preview shows the first working set from the most recent matching setup, if available. Swiping alone leaves the workout unchanged. Finish or clear any pending set before switching. An unused heading is replaced. After a logged set, changing the attachment starts a new block and preserves the earlier sets. Choosing a handle does not change the L/R setting.

## Personal equipment

Coach → Browse machines by brand opens the machine library. Filter by brand or search a movement. Expand a row to compare recent working sets. The side selector defaults to the most recent matching mode, or L/R for kneeling curls and independent machines with no matching history. Illustrations are examples. Brand alone cannot establish a model, resistance profile or starting weight.

Choose Lat Pulldown for the cable attachment carousel. Narrow neutral and a wide lat bar have separate histories. A fixed branded pulldown offers a grip selection only when appropriate for the actual machine. Versa Gripps can be recorded separately on supported pulling movements. Wrist cuffs are available for raises, and ankle cuffs for Cable Hip Abduction, Cable Hip Adduction and Cable Leg Curl. Double-loop straps have a separate entry from braided ropes.

Name my gear adds an optional label to an attachment. The name is part of the exercise heading and therefore included wherever headings are exported. Recently logged named setups reappear as shortcuts on the same attachment after history reloads. Changing the nickname creates a new history key. Earlier workouts are not rewritten.

Choose Unilateral to see machines with independent arms or rollers. The two stack machines and three plate-loaded machines have distinct history keys even if you log both sides together. When logging separately, enter the load on one side. Older generic headings remain available unchanged.

Green arrows show motion, gold dots mark pivots and blue identifies a cable or a plate. Insets show the two sides at different heights. The drawings simplify linkage and cable routing. Additional examples include the [MTS leg extension](https://www.lifefitness.com/en-us/catalog/strength-training/selectorized/hammer-strength-mts-iso-lateral-leg-extension), [plate-loaded row](https://www.lifefitness.com/en-us/catalog/strength-training/plate-loaded/plate-loaded-iso-lateral-row) and [front lat pulldown](https://www.lifefitness.com/en-us/catalog/strength-training/plate-loaded/plate-loaded-iso-lateral-front-lat-pulldown).

Other references include the [MTS kneeling curl](https://www.lifefitness.com/en-us/catalog/strength-training/selectorized/hammer-strength-mts-kneeling-leg-curl), [prone curl](https://www.lifefitness.com/en-eu/catalog/strength-training/plate-loaded/plate-loaded-iso-lateral-leg-curl), [Cybex seated curl](https://locator.lifefitness.com/vr1-seated-leg-curl-specs.aspx), [PRIME row](https://www.primefitnessusa.com/products/hybrid-seated-row), [pulldown](https://www.primefitnessusa.com/products/hybrid-lat-pulldown) and [arm curl](https://www.primefitnessusa.com/products/hybrid-arm-curl).

## Timing and recovery

- Enable Lock screen timer in Settings → Preferences or the active workout menu. Allow notifications and leave the editor on a live set row. The silent notification starts and stops the clock. Tap Log only if the shown suggestion matches what you did. Reopen the app to change reps or weight. Lock screen visibility depends on Android preferences. Closing the editor or killing the process ends the live controls.
- A finish recorded at least an hour after the last timed set is treated as idle time in duration calculations. The historical source record is preserved. Longer pauses between actual sets retain the separate session-gap rule.
- Settings → Data → Automatic backups shows up to seven private recovery copies. A change to finished workout revisions triggers a new copy while the app runs. Each archive is read back and checked before rotation. Export any copy to another location for protection against uninstall or loss of the device. Restore from backup replaces the current database.

## Optional Drive file

Open Settings → Data → Assistant summary. Choose a new text file in a private folder under Google Drive in the Android document picker. A local folder stays local. The selected provider must support persistent write access and reopening a document for replacement. No Drive password or model API key is needed.

The file lists up to 90 completed workouts, newest first. It includes local dates with UTC offsets, categories, exercise names, recorded set counts and top sets per unit. It excludes titles, learnings, raw drafts, backups, user identifiers and app settings. Exercise and category names are user-entered and may themselves be sensitive.

The app observes committed Room changes while the activity is alive and rebuilds the summary on app launch. It retries failed writes three times. The provider handles network delivery. A provider write is not confirmation of cloud upload. Verify the file's contents in Drive after the first export and after a test edit. A failed replacement can leave a partial file. Use Refresh now to regenerate it. The summary is never used for restoration.

Turn off releases the write grant. Delete the file separately in Drive. Disconnect any assistant separately. The app neither configures connected assistants nor trains a model. Give an assistant access only if you accept its data handling and permissions.

For device validation, check cancel, private folder selection, offline logging, reconnect, editing and deleting a finished workout, and turning off before another finish. Do not send real workout data to issue trackers.

## Continuing and comparing sessions

Starting another session during the automatic finish grace period prompts for Continue or Finish and start new. Continuing opens the same note. History offers Review together for the first two visible finished sessions of the same category when their estimated end-to-start gap is at most an hour. Select two older entries to review them instead. The combined view flags matching runs of at least two sets at the boundary, even under different exercise names. This is a review aid only. No workouts are merged, deleted or reclassified. Durations are shown separately.

Submitting an identical untimed keypad set within five seconds asks whether to keep both. A second Next within 350 ms on the newly opened empty row is ignored. Gap means time between log actions. Set and Rest use timer measurements. Change measures time since the previous exercise while changing blocks and may include other activities. Manual gaps up to five seconds no longer count as inferred rest. Prior records are not rewritten.

## Coach context

Swipe between up to six suggestions beside Coach between exercises. Tap to choose one. The full Coach sheet still offers the library and substitutions. Search includes earlier spellings seen under the same recognized equipment key. The coach prefers prior sessions within one exercise position of the current slot, and avoids automatic increases for unfamiliar positions, unsupported load steps or unusually short measured rests. This is a heuristic. The coach uses the first uninterrupted segment of grouped reps while workout volume retains the total. The equipment history does not infer a person's available weights with certainty.

Settings shows the current build and summary connection. Each installation owns a separate database. A local provider write cannot verify cloud upload. See [summary delivery](ASSISTANT_SUMMARY.md).
