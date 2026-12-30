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

Exercise ranking is local. It considers category, recent sessions, already logged movements and optional goal ranges. Three identical first sets trigger a question about effort. They do not prove a plateau. Live volume uses the current session's inferred working sets and fractional primary/secondary credits. A missing mapping makes totals incomplete.

## Optional Drive file

Open Settings → Data → Assistant summary. Choose a new text file in a private folder under Google Drive in the Android document picker. A local folder stays local. The selected provider must support persistent write access and reopening a document for replacement. No Drive password or model API key is needed.

The file lists up to 90 completed workouts, newest first. It includes local dates with UTC offsets, categories, exercise names, recorded set counts and top sets per unit. It excludes titles, learnings, raw drafts, backups, user identifiers and app settings. Exercise and category names are user-entered and may themselves be sensitive.

The app observes committed Room changes while the activity is alive and rebuilds the summary on app launch. It retries failed writes three times. The provider handles network delivery. A provider write is not confirmation of cloud upload. Verify the file's contents in Drive after the first export and after a test edit. A failed replacement can leave a partial file. Use Refresh now to regenerate it. The summary is never used for restoration.

Turn off releases the write grant. Delete the file separately in Drive. Disconnect any assistant separately. The app neither configures connected assistants nor trains a model. Give an assistant access only if you accept its data handling and permissions.

For device validation, check cancel, private folder selection, offline logging, reconnect, editing and deleting a finished workout, and turning off before another finish. Do not send real workout data to issue trackers.
