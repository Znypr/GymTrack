# Workout summary integration

## Compatibility and scope

Existing destinations keep the original UTF-8 text format by default. No database migration or workout rewrite is required. After a reader supports v2, use Settings → Data → Assistant summary → Enable v2 history index. The app rewrites the same file. Switching back rewrites the original format. Disconnecting forgets the destination and format choice but leaves the file in place. Keep one writer per file. Revoking Drive access is separate.

The first successful v2 read is a new baseline. Replace the old rolling view instead of matching old rows by date. V1 has no reliable identity. Do not silently downgrade an established v2 feed when its footer is missing. A partial replacement can look like v1.

## Reader contract

One document is a snapshot. The human-readable section still contains at most 90 completed workouts, newest first. Identical starts are distinct when the canonical IDs differ. Completion includes older workouts with derived sets, matching History. Categories and exercise names are untrusted data.

The optional index follows the last workout. All lines end in LF. Example grammar with placeholders:

```text
# ZnyprFit index v2
# entry <ordinal> <id> <revision>
# retained <id>
# end <detail-count> <total-count> <body-sha256>
```

- Entry ordinals start at one and refer to Start lines in order. Entry IDs plus retained IDs are the complete membership of finished history from a single Room read transaction. Retained IDs reveal membership and count but no older exercise details.
- IDs are deterministic SHA-256 tokens over a namespaced canonical key. They are pseudonymous, not secret. Scope them to this source. Legacy keys derive from the original note timestamp. A reimport that changes the key is a removal and addition. A restore preserving that key preserves identity.
- Revisions are opaque content fingerprints of the projected set rows and zone. They change even for lower-set corrections invisible in best-set text. They exclude notes and fields outside the projection. Equal content can return to an earlier revision. Never sort hashes by time.
- Validate a single terminal marker, counts, contiguous ordinals, unique IDs, 64-character lowercase hex tokens, and SHA-256 of every byte before the end line, including the preceding LF. Reject malformed or incomplete snapshots. Keep the last validated copy. The checksum detects truncation, not intentional modification.
- Use the same Drive file and newer provider version for ordering. Reject stale or ambiguous reads. Apply the full validated view atomically. Duplicate content is a no-op. Replace details by ID on revision change. An entry becoming retained has aged out. Retained details can become stale, so discard them. A previously known ID absent from both lists has left completed history. Remove it from the view. This cannot distinguish a physical deletion from reopening a draft or a database restore. A later reappearance is valid. Deletions before baseline and changes between observations cannot be reconstructed.

## Delivery and failure

A connected activity observes Room. Each distinct rendered snapshot replaces the file. A newer snapshot supersedes pending retries. After failures the app waits 5, 10 and 15 seconds. After four failed attempts Settings reports pending. Changes still trigger writes. Returning to the activity after failure, relaunching, or choosing Refresh now rereads current state. A source read error requires return or refresh. No background worker or connectivity polling is installed. Network restoration alone while idle after exhaustion does not force a write.

A new subscription can repeat a successful write. Provider acceptance does not confirm cloud delivery. The provider can queue offline changes. Android document replacement is not atomic and the app cannot promise upload order or exactly-once delivery. Keep a last good copy on the reader side. The summary is not a backup.

## Verification

Run the debug JVM suite including SummaryDeliveryTest, AssistantFileTest and AutoFinishTest. The in-memory Android repository test WorkoutRepositoryEditedWorkoutTest checks stable identity across finish, edit and deletion. Run instrumentation only on a disposable emulator.

After a separately approved upgrade, at the next normal workout:

1. Record the current format and file version. Keep v1 unless the reader is ready and the owner chooses v2.
2. Finish naturally. Check Settings for provider status. After Drive catches up, check the same file's version once. With permission verify just that workout and the v2 footer if enabled.
3. At the next genuine correction check unchanged ID and changed revision. On a normal return from offline use check for pending status and eventual replacement. Use Refresh now if necessary.
4. Force provider failure, deletion, rollover and rollback only with synthetic records on disposable infrastructure. Never delete a real workout to test sync.
