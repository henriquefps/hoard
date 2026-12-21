# ADR 0003: Storage — SQLite for data, Android Keystore for passwords

- **Date**: 2026-11-08
- **Status**: Accepted

## Context

Hoard stores machines, their addresses, favorite folders, a transfer history and a few settings.
It also needs SMB passwords, which must survive app restarts but should never be readable by the
WebView or end up in a backup of the database.

## Decision

**SQLite via `@capacitor-community/sqlite`** on Android, database `hoard`, with versioned
migrations tracked by `PRAGMA user_version` (`src/db/migrations.ts`, the pattern from home-apps).
Each migration runs in a transaction with its version bump; released migrations are never edited.
`PRAGMA foreign_keys = ON` on every connection.

Every screen goes through one small query interface, `Db` (`src/db/db.ts`: `query`, `run`,
`execute`, `transaction`), with two implementations:

- `capacitorDb.ts` on Android;
- `sqljsDb.ts` in the browser (`bun run dev`) and in unit tests: **sql.js**, SQLite compiled to
  WebAssembly, so the same SQL and migrations run everywhere. The browser copy is saved to
  `localStorage` (`hoard.devdb`) and seeded once with the web mock's demo machines. We chose sql.js
  directly over jeep-sqlite (which wraps it in a web component plus IndexedDB) because it is less
  machinery and also runs in Node for the tests.

Schema (v7), ids are TEXT UUIDs created by the app and shared with the native plugin:

| Table               | Columns                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `machines`          | id, name, icon, color, username, domain, server_guid (nullable), sort_order, created_at                                                                                                                                                                                                                                                                                                                                                                                                                            |
| `machine_addresses` | id, machine_id → machines (cascade), host, port (445), kind (`local`/`tailscale`/`other`), label, sort_order                                                                                                                                                                                                                                                                                                                                                                                                       |
| `favorites`         | id, location_id (machine id, `device` or `vol-<uuid>`), machine_id → machines (cascade; null for local locations), share (`''` for local), path (`""` = root), label, sort_order, created_at; unique (location_id, share, path). v3, [ADR 0005](0005-locations.md)                                                                                                                                                                                                                                                 |
| `transfers`         | id, op (`copy`/`move`), source_location_id, source_machine_id → machines (cascade, null unless a machine), source_share, source_paths (JSON array; `incoming`: item indexes), dest_location_id (machine id, `device`, `vol-<uuid>`, `tree`), dest_machine_id → machines (cascade), dest_share, dest_path, dest_tree_uri, name, conflict, size, bytes_done, items_total, items_done, items_failed, items_skipped, state, error_code, error, created_at, finished_at. v4, [ADR 0007](0007-transfers-any-location.md) |
| `settings`          | key, value (JSON)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| `manual_shares`     | machine_id → machines (cascade), name (`COLLATE NOCASE`), created_at; primary key (machine_id, name). v2: shares opened by name that the server does not list                                                                                                                                                                                                                                                                                                                                                      |
| `cull_sessions`     | location_id, share (`''` for local), path, started_at, last_visited_at, last_shot_id, shot_count; primary key (location_id, share, path). v5: one culled folder, [ADR 0008](0008-culling.md)                                                                                                                                                                                                                                                                                                                       |
| `cull_decisions`    | location_id, share, path, shot_id (lowercase stem: a RAW + JPEG pair is one shot), flag (`pick`/`reject`/null), rating (0..5), updated_at; primary key (location_id, share, path, shot_id). A row exists only while a shot is flagged or rated. v5                                                                                                                                                                                                                                                                 |
| `cull_destinations` | source_location_id, source_share, location_id, share, path, label, options (JSON), updated_at; primary key (source_location_id, source_share): the last "Copy picks" destination per source. v5                                                                                                                                                                                                                                                                                                                    |
| `cull_analysis`     | location_id, share, path (the analysed file: the shot's RAW, else its JPEG), folder, size, modified_at (as listed), version, analysis (JSON `CullAnalysis`), analysed_at; primary key (location_id, share, path), index (location_id, share, folder). A cache: valid while size, modified time and the analysis version match. v6, [ADR 0009](0009-assisted-culling.md)                                                                                                                                            |
| `cull_sidecars`     | location_id, share, path, shot_id, decided_at (ms, Hoard's last decision on the shot, unmarking included), sidecar_mtime (ms, the XMP sidecar's mtime when Hoard last wrote or imported it), synced (1: that sidecar held Hoard's latest decision); primary key (location_id, share, path, shot_id). Kept when an unmarked shot's `cull_decisions` row is deleted. The import rule of [ADR 0011](0011-culling-sidecars.md) compares a sidecar's mtime with these. v7                                               |

Known `settings` keys (no migration needed, the table is key/value; validated with defaults in
`src/features/settings/settings.ts`): `showHiddenFiles`, `defaultSort` (`{ key, direction }`),
`defaultConflict` (`ask` / `rename` / `overwrite` / `skip`), `recentDestinations` (the destination picker's "Recent", newest first; 1.4), `lastDestination` (≤ 1.3, no longer read), `probeTimeoutMs`,
`onboarded`, `storageIntroSeen` (the all files access screen was shown, ADR 0005), `cullAutoAdvance`
(ADR 0008), `cullBlurSensitivity` / `cullEyesSensitivity` (`low` / `medium` / `high`), `cullBurstGapMs` (ADR 0009),
`cullXmpSidecars` (1.6–1.8, "Copy picks" XMP; dropped by migration v7), `cullSaveXmp` (decisions written to XMP sidecars, on by
default) and `cullXmpHidden` (new sidecars as `.<stem>.xmp`) (ADR 0011, 1.9), `cullSwipeDecide` (ADR 0008, 1.7), `revealStreamNoteSeen` (ADR 0010, 1.8: the SMB note before "Edit in Reveal" was dismissed for good), and in the browser build `demoSeeded` / `worstCaseSeeded`.

The culling tables (v5–v7) have no foreign keys: local locations are not rows. `deleteMachine` clears a
machine's culling rows (decisions, sessions, destinations, analyses, sidecar times) in the same transaction. The SQLite adapters treat a transaction that begins
while another is open as nested (they cannot tell the two apart), so callers that write in quick
succession (culling decisions) serialize their writes. Since 1.9 the Capacitor adapter also runs top-level
transactions and standalone writes one after another (the plugin refuses `beginTransaction` while another
statement's own transaction is open).

The transfer service writes progress (bytes and item counts) to `transfers` at most once a second per job (plus every
state change); speed and the active host live only in memory, fed by `transferProgress`.

**Passwords never touch SQLite, localStorage or any JS-side storage.** `HoardSmb.setCredentials`
sends the password once to native code, which encrypts it with an AES-GCM key held in the
**Android Keystore** (non-exportable) and keeps only the ciphertext in app-private storage. No
plugin method returns a password; `connect`, `startTransfer` and streams look credentials up natively by
`machineId`. Deleting a machine also calls `deleteCredentials`.

Theme, palette and language are per-device conveniences in `localStorage`, as in other hfps apps. Since Hoard 2's
phase 2c they are also mirrored into `settings` (`themeMode`, `palette`, `language`, `textViewer`, written by
`AppearanceMirror`, never read by Hoard 1) so the native importer carries them (ADR 0019).

### Room version 2 (Hoard 2.2.0)

`HoardMigrations.MIGRATION_1_2` (schema `core/data/schemas/…/2.json`, `MigrationTest`):

- **`reveal_copies`** (`uri` primary key, `source_key`, `source_path`, `size`, `modified_ms`, `copied_at`; index
  `index_reveal_copies_source` on `(source_key, source_path)`): each photo copied into MediaStore for Reveal, with the
  source's size and mtime when copied, so the next hand-off of an unchanged source reuses the copy; a source copied
  again after it changed has several rows (ADR 0010 amendment "2.2.0: local copies"). "Delete copies" deletes only
  these rows' files.
  `source_key` is the location's cache key (`<machine id>/<share>`, `device`, `vol-<uuid>`).
- `settings.cullSaveXmp` set to `false` (ADR 0011 amendment "export on demand").

### Room version 3 (Hoard 2.2.1)

`HoardMigrations.MIGRATION_2_3` (schema `core/data/schemas/…/3.json`, `MigrationTest`):

- **`cull_sidecar_reads`** (`location_id`, `share`, `path`, `shot_id` primary key; `name`, `size`, `modified_ms`,
  `rating`, `flag`, `label`): what Hoard last read from each shot's XMP sidecar, for the first-read rule of
  [ADR 0011](0011-culling-sidecars.md) (amendment "2.2.1"). Created empty. "Export XMP" writes rows for the sidecars it
  writes; a sidecar gone from a complete listing loses its row; `deleteMachine` and "Delete rejects" clear them too.
  `cull_sidecars` is unchanged (still Hoard 1's schema v7).

### Room version 4 (Hoard 2.3.0)

`HoardMigrations.MIGRATION_3_4` (schema `core/data/schemas/…/4.json`, `MigrationTest`), for the trash of
[ADR 0023](0023-trash.md). Both tables are created empty; times are Unix ms:

- **`trash_entries`** (`id` primary key; `run_id`, `location_id`, `share`, `trash_root`, `day_folder`, `original_path`,
  `trashed_path`, `shot_key`, `is_directory`, `size`, `modified_ms`, `trashed_at`, `media_uri`, `expires_at`,
  `server_item_id`, `server_folder_id`, `state`; indexes `index_trash_entries_original` on `(location_id, share,
  original_path)` and `index_trash_entries_state` on `state`): one row per file Hoard moved into a `.hoard-trash`
  folder (the index, rebuilt by listing the folders) or into the phone's MediaStore trash (the record, phase A3).
  `state` is `moving` | `trashed` | `restoring` | `purging`; a row is written `moving` before its move and settled
  after, so a killed process resumes or rolls back. `run_id` groups a run's rows (`scan` for rows found by listing).
- **`trash_roots`** (`location_id`, `share`, `root_path` primary key; `last_listed`, `server_folder_id`): every folder
  holding a `.hoard-trash` that Hoard trashed into or found; auto-empty visits each reachable one.
- Settings: `trashAutoEmptyDays` (JSON number, one of 7, 30, 90 or 0 = off; 30 when unset or invalid).
- Settings: `cullResumeDismissedAt` (JSON string, the `last_visited_at` of the culling session whose "Continue selecting" row was dismissed; ADR 0026).

## Consequences

- No secret ever reaches a backup. The app opts out of Android backup and device-to-device
  transfer entirely (`allowBackup="false"` plus `data_extraction_rules.xml`): the Keystore key would
  not migrate anyway, and SAF grants do not survive a move. A new phone starts empty.
- The transfers table mirrors native jobs (per-item states stay native, `getTransferItems`). After
  the app was killed the UI reconciles it with `HoardSmb.getTransfers()` and then
  `acknowledgeTransfers`.
- The web build ships the sql.js WebAssembly file (about 650 KB) in `dist/`; Android loads it only on
  the web code path, so it costs APK size but no startup time.
