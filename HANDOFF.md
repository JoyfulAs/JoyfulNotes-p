# Handoff, 2026-12-24

PR #4 (`fully-offline`) is merged into `main` at the user's request. **0.909 is NOT released.**
Latest release is v0.908. Do not publish until the user asks.

## Next mission
After the user approves that the scanner is good: build a fully functional basic calculator in the
app that does everything a 12th year (final school year) student needs. Do not start it before that
approval. Keep it offline.

## State
Work for 0.910 is on branch `improve-0.910`. **Not merged, not released.** 0.909 is merged but not
released. Do not merge or publish until the user asks.

Added in 0.910: scanner finds the whole page (tested on the user's photo of a workbook page) and
retakes blurred shots; turning selected ink and typed text; first-use gesture hints; bigger text box
handles; cutting inside the Images to PDF swipe view; wider Pages pop-ups; new ruler icon; tabs; side
PDF; reading text from scanned pages (Tesseract, Arabic and English, files in `app/src/main/assets`).

## Waiting on the user
- Is the scanner good now? Approval starts the next mission.
- Not tried on a real device by us: blur threshold (`Sharpness.BLURRED`), hint timing, turning, tabs,
  side PDF, text reading speed, tablet layout.

## Still not in the app
Reordering the bottom bar, night page colour, accent colour choice, large text, high contrast,
certificate signatures, editing the PDF's own text.

## Testing without an Android SDK
Pure Kotlin in `core-ink/model` compiles with the Kotlin compiler jars in `/opt/gradle/lib`.
Everything else needs Actions > Build APK run by hand on the branch (publish unticked).

## Releasing (only when asked)
Actions > Build APK > Run workflow on `main` with `publish` ticked. Notes: RELEASE_NOTES.md.
Builds take about 25 minutes and run only by hand; PRs run unit tests only.
