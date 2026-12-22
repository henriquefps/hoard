# ADR 0026: Usability review after the first real culling session

- **Date**: 2026-12-21
- **Status**: Accepted for 2.11.0 and 2.12.0. Android app only; no server or `/v1` change.

## Context

The owner culled a real shoot straight from the camera (USB) and copied the picks out. Culling works; getting around
it does not. What he reported, and what the code does today:

| Reported | Cause |
| --- | --- |
| "Copy picks" is hidden behind an odd chequered flag | `FinishMenu` is an icon-only menu in the culling grid's top bar |
| No drag to select many photos while the grid scrolls | the Gallery only toggles on tap / long press; the culling grid has no selection (long press toggles a burst) |
| After a second round, every pick is copied again and the conflict question appears | `planCopy` takes every pick; nothing compares with the destination |
| Favourites get dragged by accident | `DragHandle` is always shown next to ⋯ and starts dragging on touch |
| Several favourites called "Downloads" look the same | the machine colour (`machines.color`) can be chosen in the machine form but Files never draws it; Rename exists only inside ⋯ |
| The toast covers the culling buttons | the shell's one `SnackbarHost` sits 72 dp from the bottom, over the viewer's decision bar |
| The bottom bar is thick, the layout feels off | Material's 80 dp `NavigationBar`, plus the card's 8 dp margin; photo grids sit inside a framed card |
| The docked bar still looks dated and cuts the photos with a black band | a full-width row on `background` under the grid (F) |
| Icons are confusing in culling and the Gallery | up to six icons in a top bar, four control rows before the first photo, up to five badges per cell |
| Settings feel dense and wordy | an intro on each page, a sentence under nearly every row, and every choice spread out as three to five rows |
| Compressing videos works but is unpleasant | the page is three levels deep in Settings and mixes GPU and AV1 notes with the one step that needs the user |

## Principles

1. **The next step is a labelled button at the bottom**, where the thumb is. Icon-only actions are for what is
   universally known (back, search, close, ⋯). A top bar has at most two icons and ⋯.
2. **Photos own the screen.** Photo grids are edge to edge: no card, no side margin. Lists and settings use grouped cards.
3. **A mark means an exception.** What is true of most cells is not drawn on every cell.
4. **Nothing transient covers a control.**
5. **One gesture for selecting**, the same in every grid and list.
6. **Show the state, explain at the decision.** Text on a page must earn its place.
7. No feature is removed. What is used rarely moves into ⋯ or a sheet.

## Decisions

### A. Shell, selection and messages (design system + Gallery)

- The navigation of a phone in portrait is a floating pill (F).
- `HfpsMediaScaffold`: top bar, then content edge to edge on `background`. Used by the Gallery and the culling grid.
- `HfpsActionBar`: a bottom bar of up to four labelled actions (icon over a 12 sp label) and "More", on `background`
  with a hairline. While something is selected it **replaces** the navigation; the top bar shows ✕, the count
  (and size when known) and Select all (an icon with large fonts). Next to a rail, the rail stays and the bar goes under
  the content. All labels of a bottom bar have one size, which goes down with large fonts (never under 12 dp) before a
  word is broken.
- **Drag to select**: one shared modifier in the app's common UI over a pure, JVM-tested model.
  - Long press selects the item; without lifting, dragging extends a contiguous range from it to the finger, in
    display order. Going back shrinks the range. What was selected before the drag stays as it was.
  - While already selecting, a drag that starts **sideways** also selects (from an unselected item) or clears (from a
    selected one). A vertical drag still scrolls.
  - Near the top and bottom edges the list scrolls by itself, faster the closer to the edge, and keeps extending.
  - One haptic tick per item that enters the range. Pinch, the fast scroller and pull to refresh keep working.
  - Nothing above the list appears or leaves when a selection starts, so the photos stay under the finger.
  - Used by the Gallery, the culling grid (B) and the Files list.
- Files actions in the action bar: Copy, Move, Share, Delete, and the rest in More.
- Messages: the host asks the current screen where a message may go. Default: directly above whatever bar is really at
  the bottom (measured, no constants); a screen marks a bar of its own that messages must clear. Full-screen viewers
  place it **under the top bar** as a compact one-line pill with its action, 2.5 s, replaced (never queued) by the
  next one. Touches outside the pill reach what is behind it.
- Gallery top bar: search, filter, ⋯ (Devices, Go to a month, Compress videos, Trash, Settings).
- Gallery cell marks, when paired: the only source mark is a struck cloud, for a photo that is not on the server. No
  mark means it is on the server, also on the phone or not; the content description, the viewer's details ("Where")
  and the filter say which. Backup waiting / uploading / paused / failed, "deleted from the phone" and compressing
  stay, and replace the source mark; one mark at a time, a failure first. "Compressed" and "freed from the phone" have
  no mark of their own. Unpaired: no source mark. A pair or RAW says "RAW". The content description says all of it.
  Selected cells: check in the top-left corner and an inset photo, no centre check.
- Gallery actions in the action bar: Save to device, Compress, Trash, as they apply.

### B. Culling

- **Top bar**: back, the folder with "120 photos · 18 picked" under it, filter (with a count when stars or analysis
  filter), ⋯ (Suggest, Edit picks in Reveal, Edit shown in Reveal, Export XMP, Move rejects to trash, Culling settings; an
  action with nothing to act on is not listed). The flag, play and sparkle icons and the header's gear and stack icons go.
- **Header**: one row of chips, All / Unmarked / Picked / Rejected with their counts; it scrolls away with the grid. A
  thin progress line sits under the top bar. Stars, analysis, sort and "Stack bursts" (in time order) live in one filter
  sheet, applied as they change. "All shots analysed" is not shown; analysis is mentioned only while it runs or when it
  failed.
- **Bottom bar**: always there. Nothing picked: one primary button, "Start" or "Continue". With picks: "Copy 18 picks" as
  the primary button, and "Continue" as the secondary one while unmarked photos remain. Rejects to trash stay in ⋯.
- **Selection**: long press and drag (A). Actions: Pick, Reject, Copy, More (Clear marks, Edit in Reveal, Export XMP,
  Move to trash). While something is selected the accent is only the selection's tick: the other marks take the scrim of
  the analysis badges. Pick, Reject and Clear (flags and stars) on a selection are one undo step and end it. Selecting a
  stacked burst selects its frames, and the count says photos. A burst opens and closes by its badge. Only the selected
  photos that the filters show count, and are acted on.
- **Marks**: the RAW+JPG badge only in a folder with mixed kinds. Analysis marks are small scrim badges with a coloured
  icon, not filled circles. An unresolved burst has no coloured frame, just its count badge.
- **Viewer**: messages follow A, so ✕, stars and ✓ are never covered, and fit one line on a phone next to "Undo". The top
  bar has Undo, Details and ⋯; Compare is in ⋯, and in a burst in the bottom row. The photo's flag shows only on the
  bottom buttons.
- **Copying only what is new**:
  - When the copy sheet opens (and after the destination or file choice changes) the destination folder and the source
    folder are listed once, read-only, and each file compared as both are at that moment: same name (ignoring case), same
    size **and** same modified time (2 s tolerance, for FAT) is "already there". Any doubt counts as **not** there: a time
    unknown on either side (FAT's 1980 "no time" included), a file missing from the source listing, a listing that fails
    or takes over 10 s, a destination only another app can list. Culling's own list of the source is as old as its
    opening, so a photo edited in place since then would pass for the old copy.
  - The sheet leads with the result: "5 new photos · 13 already there", and copies the 5. A switch, "Copy the ones
    already there too", is off. A file with the same name but other content goes through the usual conflict question.
  - A photo is "copied" only when every file it would copy is there (both files of a RAW+JPG pair; a copy writes no
    sidecars, ADR 0011). When one is missing, only that one is copied. With all of them there, the bottom button becomes
    "Picks copied", still opens the sheet, and the sheet says so.
  - The bottom button's number is new picks ("Copy 5 new picks") when the remembered destination answers in the
    background, else all picks. It is asked again when the app comes back, a transfer ends or a sheet closes.
  - While a transfer into that same folder is on its way (queued, running, or waiting for a conflict answer), the button
    says "Copying…" and opens Transfers, and the sheet says a copy is already running there and copies nothing: what is not
    copied yet would count as new, and a second copy would duplicate it. A failed or cancelled transfer does not block.
  - This never marks, hides or deletes a photo, and never feeds a delete: it only shortens a copy.
  - The sheet copies the selection when opened from one, whatever the marks.
  - A copy that cannot start says so in the sheet, which stays open (a message would be behind it).
- The remembered destination and options stay as they are. The sheet shows the destination as its first row.

### C. Files

- No drag handles in the normal list. ⋯ › "Reorder" (favourites or machines) enters reorder mode for that group: handles
  replace ⋯, rows do not open, the top bar says "Reorder" with Done; back also ends it. Move up / down stay in ⋯.
- A machine's colour is drawn on its tile and on the tile of every favourite in it. The seven colours move to the
  design system with a light and a dark value, contrast-checked for an icon on its own 14 % tint (3:1). A machine with
  no colour, the phone and drives use `primary`. The machine form previews the tile.
- Favourites: the machine's name comes first under the label. Adding one whose name is taken names it
  "Downloads (Studio)"; the message after adding has "Rename". Existing labels are not rewritten.
- **A camera or card**: a removable drive with a DCIM folder gets a "Select photos" button that opens culling on its
  photo folder, or a short chooser (newest first, with counts) when there are several.
- **Continue selecting**: the culling session visited last among those in progress (at least one photo picked or rejected,
  at least one not yet), within 7 days of that visit and if its location is reachable (a machine's route answers; on the
  phone or a drive, the folder is still there), is one row at the top of Files ("100MSDCF · 24 of 120"), dismissable.
  A folder only looked at is never offered and does not hide an older session. Dismissed, a session stays away until its
  folder is opened for culling again. Starting a copy of the picks dismisses it too.
- Files top bar: Transfers while one runs or failed recently, and ⋯ (Transfers, Trash, Settings).
- A drive's line is its kind and free space ("SD card · 535 MB free"), or "Read-only"; the bar shows how full it is.
- The Files hub uses grouped cards. The folder list is full width, without a frame.

### D. Compress videos

- Reached from the Gallery's ⋯ (still listed under Settings › Photo server), a selection, and a video in the viewer
  (its ⋯ › Compress, for a video on the server that is not compressed).
- The page, top to bottom:
  1. **Needs you**, only when it does: "28 videos are ready. Replacing them frees 1.9 GB on this phone." with Replace,
     Keep the originals, and one line on what Android will ask. The same step is not shown twice on the page: a job that
     only waits for this has no card in Now.
  2. **Now**: one card per job with its stage in words ("Compressing on the server, 12 of 28", "Downloading to this
     phone, 3 of 28", "Waiting for free space on the NAS: empty the trash"), one bar, the time left, Pause and Cancel. A
     job for this phone shows the server's stage until the server is done, then the phone's. An automatic folder has a card
     while it works, without Pause and Cancel (its switch turns it off). A replace or restore on this phone that belongs to
     no unfinished job is a card called "This phone".
  3. **Largest videos**: the twenty largest that are not compressed, with size and place, selectable (A), the total at the
     bottom and "Compress". They come from the items the Gallery keeps of the server, only where that place can be
     compressed now. The server's estimate of the largest ones then leaves out what it would skip (compressed by another
     tool, too little to save); without its answer they stay.
  4. **Automatic folders**.
  5. **History**: total saved, what is still in the trash, what was freed on this phone, then one line per job (its folder
     or day, and how much smaller its videos are); tap for the details: skipped and failed videos with their reasons,
     and what this phone did.
- What is wrong (a place that cannot be compressed, no access to all files, the server not answering) is one sentence each
  at the top.
- GPU, AV1 and night-window notes are only on the server's setup page.
- The sheet leads with the outcome in large type ("3.1 GB → about 1.2 GB", "about 14 min"), then quality, then a
  collapsed "4 videos are left out" with the reasons, then where the originals go and for how long.
- What the engine, consent and server do is unchanged (ADR 0025).

### E. Settings

The pages explain so much that they read as complicated. Two things make them dense: a sentence under almost everything,
and every option of every choice spread out as rows. Settings show **what is set**; the explanation appears **where the
user decides**.

Text:

- No intro line on Settings pages. The title and the rows say what a page is.
- A row has a title and, at the end, its value. No subtitle that repeats the title, lists what is inside, or
  describes the normal state ("Allowed: Hoard can browse…" is the value "Allowed").
- A sentence stays on the page only when leaving it out could cost the user something: what is lost, what is sent or
  exposed (unencrypted HTTP), something that is broken or needs an action now. One sentence, at most two lines on a
  phone at normal font size, at most one per group.
- Group headings only where a page has two or more groups that need telling apart.
- Everything else that is worth knowing moves into the chooser sheet, next to the options, or into the confirmation.
  Nothing useful is deleted, it is moved; what only restates the interface is deleted.

Choices:

- A choice is **one row with its value** that opens a sheet with the options (check mark on the chosen one), each
  with a short line only where its name is not enough. Applied on tap; the sheet closes.
- Exceptions: theme is a three-part segmented control, and the palette one row of five colour swatches, named for TalkBack.
- An access Android gives (all files, media management) is a row too; its sheet says what it changes and opens Android's
  screen.
- With large fonts (over 130 %) a row's value goes under its title, uncut.

The pages:

| Page | On the page |
| --- | --- |
| Settings | Groups of navigation rows with values (server name, backup state, cache size, theme, "30 days", version), no subtitles or headings. A server icon for the photo server |
| Photo server | Paired: name (its sheet has the version, the items on the server, the decisions waiting to sync and the other apps of this phone), last sync, Sync now, Address, Compress videos, Mapped folders (a count, opens its own page with the explanation), Unpair alone at the end with its one sentence. A sync that failed and plain HTTP each have their sentence under their group. Unpaired: one line on what the server does, and "Pair" |
| Phone backup | What is on, with Back up now while a folder is on. Folders: a switch each, its name and one short state line, the path only when two folders share a name or the name is not the last part of the path; under them, only that files deleted from the phone stay in the backup. What a backup copies, and where, is in the Add a folder sheet. RAW files ("Not included") while the access is missing, with the sheet of All files access. Reveal not grouped with Hoard: one sentence that leads to Photo server. Rules: Only on Wi-Fi, Only while charging, Videos only while charging. A folder's page has its path, its size and its last complete pass |
| Backup and phone folders | Backup (its state, while paired), Phone folders (how many were added, opens its page, which also has the folders Android lets Hoard save to), All files access (Allowed / Not allowed) |
| Cache and storage | One row per store with its size, Clear in the row's sheet with what clearing means. A store with nothing in it is not listed. All empty: one line saying so. While paired, a second group, "What to keep", has the three choices that hold with nothing stored: Thumbnails (on Wi-Fi, on Wi-Fi while charging, not kept) and the limits of Previews and Originals |
| Appearance and language | Theme, Palette, Language |
| Browsing and transfers | Hidden files (switch), Sort by ("Name, A to Z": field and direction in one sheet), When a file exists, Address timeout |
| Trash | Open the trash, Empty automatically ("After 30 days"), Media management (Allowed / Not allowed; Android 12 and later) |
| Photo selection | Blurry photos, Closed eyes, Burst gap (each one row), XMP as hidden files (switch; while on, it says that Lightroom does not read them) |
| About | Version, Source code, Licence, Open source licences |

The goal is that every page fits a phone without scrolling at normal font size, with lists that grow (folders) on their
own pages. The same text rules hold for the sheets and pages of A to D.

This departs on purpose from the hfps kit's settings guide (an intro on every screen, a line under every control, two to
five options shown in place).

- From 840 dp: master-detail, the first page selected. Mapped folders and Phone folders open in the detail pane, with
  back to their page; Backup, Compress videos, Trash, Pair and the licences are screens of their own.
- The phone backup never runs while the battery is low; no page says so.

### F. Floating navigation

- On a phone in portrait the navigation (Gallery, Files) is `HfpsNavigationPill`: centred, as wide as its content, 8 dp
  above the system inset. Each destination has a 24 dp icon and its label side by side, in a 48 dp target; the active one
  is on a 14 % tint of `primary` with the fill icon. With large fonts both labels get smaller together (never under
  12 dp) before one is cut. The rail and which screens show the navigation do not change.
- Its surface (`HfpsFloatingSurface`) is `card` at 98 %, a hairline and a soft shadow, in every palette and theme. No blur.
- The content goes behind it to the bottom of the screen. The shell measures what floats and gives it to the screens as
  `LocalBottomCover`; a list adds it to the end of its padding, so its last item scrolls to above the pill. The Gallery's
  fast scroller ends there too.
- **Hiding**: it slides out after 16 dp of scroll down the list and comes back after 16 dp up (`NavigationHiding`, pure).
  It is always there at the top and at the end of the list, when the list does not scroll, on another tab or screen, after
  an action bar, and while TalkBack is on. A screen names its list with `HideNavigationWith`. The slide happens in the
  layout phase: scrolling recomposes neither the screen nor the pill.
- **Messages and the paste bar** are stacked over the pill in one column, so they are above it and go down as it slides
  out. Over the pill the paste bar is a card with the pill's surface; next to a rail, or over an action bar, it is a
  docked full-width band that takes its height from the list.
- **Action bars** stay docked and take the pill's place. The list keeps the difference between the two heights as padding,
  so it ends at the same scroll position with either and nothing jumps when a selection starts or ends.

## Delivery

2.11.0: A, C, E. 2.12.0: B, D (they use A), F. Each part is one PR. They can ship together if they are ready together.

Every PR: goldens for each changed screen on phone and tablet, light and dark, pt-BR and one at 200 % font; an emulator
run of its gestures; both locales; no data-path change except the read-only listing of a copy's two folders in B, which gets JVM
tests for name, case, size, time tolerance, unknown time, listing failure, a file missing from the source listing, and one
file of a pair missing.
