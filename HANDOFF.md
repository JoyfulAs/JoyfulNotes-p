# Handoff, 2026-12-24

PR #4 (`fully-offline`) is merged into `main` at the user's request. **0.909 is NOT released.**
Latest release is v0.908. Do not publish until the user asks.

## Next mission
After the user approves that the scanner is good: build a fully functional basic calculator in the
app that does everything a 12th year (final school year) student needs. Do not start it before that
approval. Keep it offline.

## State
Last full build with emulator smoke test: run 51532183412, passed. It covers all code in the merge.
Not tried on real paper or checked by eye by us: scanner accuracy, typing fonts, Pages pop-up on a
tablet, Arabic typing box, ruler icon. The swipe view in Images to PDF has no automated test.

## Weak points, checked against the code
1. Scanner: live outline before the shot, corners can only be dragged afterwards. Never tested on
   real paper. Ask the user for a normal-camera photo of a page that fails.
2. Gestures are hidden (2-finger undo, 3-finger redo, pen side button erase, hold to snap, hold a
   bar colour). Only the tutorial explains them; there are no first-use hints.
3. Text box move/widen handles: 14 dp dot in a 32 dp touch area (ui/Typing.kt).
4. Images to PDF: Cut opens a separate full-screen dialog from the swipe view.
5. Pages pop-up takes 72% of screen height; tablet layout unchecked.
6. Ruler icon may look crowded at real size.

## Not in the app (FEATURES.md is out of date here)
- Not built: side PDF (73-77), tabs (70), reordering the bottom bar (82), one-time hints (96),
  night page colour, accent colour choice, large text, high contrast (item 95 wrongly lists them).
- Built although FEATURES.md does not say so: backup/restore and the backup reminder (71-72),
  hidden jump log.
- Removed in 0.909: sticky notes, notes list, word look-up, searchable scan text, in-app update,
  cloud backup.
- Never had: OCR, certificate signatures, editing the PDF's own text.

## Releasing (only when asked)
Actions > Build APK > Run workflow on `main` with `publish` ticked. Notes: RELEASE_NOTES.md.
Builds take about 25 minutes and run only by hand; PRs run unit tests only.
