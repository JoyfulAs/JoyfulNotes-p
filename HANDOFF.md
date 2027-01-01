# Handoff, 2027-01-01

0.915 is on `claude/study-tools-themes-0915` (PR #6). It contains the tables work from `notes-tables`, which
never reached `main`. **Made ready to merge at the user's request; not merged, not released.** Do not merge or
publish until the user asks. After a merge, publishing is a separate step.

Ink goes into the person's own file (`Library.writeIntoOriginal`), except when the app copy differs (pages moved,
forms filled, compressed: `ink/<id>.apart`) or the file is signed. Every write over a person's file goes through
`data/SafeWrite.kt`.

Open question (2026-12-29): the user says changed bar colours are lost after closing the app. The code saves
them and it has not been reproduced.

Not covered by the device test: writing into an original file, adding an image, replacing the old file,
SafeWrite recovery, merging a locked file, tape self-test, sending a piece, the scanner magnifier, reminders,
automatic backup, the new looks. TESTING.md lists the checks by hand.
Known: if the app is killed during a self-test, the tool stays on Read. Older versions cannot read tested
tape, sent pieces or the new table settings. Backups still have a size limit (16 MB of attachments).

## Earlier, 2026-12-24

PR #4 (`fully-offline`) is merged into `main` at the user's request. **0.909 is NOT released.**
Latest release is v0.908. Do not publish until the user asks.

## Next mission
Code cleanup to make the app and its downloads smaller (the user is on limited Wi-Fi). The APK is
already arm64 only, without a debug build or zip.

## State
0.914 (branch `improve-0.910`, not merged or released): calculator (all keys, 2nd, simple keypad, `ui/CalcPad.kt`
keys for Graph and Convert), hold to delete (`ui/HoldDelete.kt`), "Write here" on the side PDF, colour picker
from the page (`ui/Eyedropper.kt`, `model/Eyedropper.kt`).
Work for 0.910 and 0.911 is on branch `improve-0.910`. **Not merged, not released.** 0.909 is merged
but not released. Do not merge or publish until the user asks.

0.910: scanner finds the whole page and retakes blurred shots; turning selected ink and typed text;
first-use gesture hints; bigger text box handles; cutting inside the Images to PDF swipe view; wider
Pages pop-ups; new ruler icon; tabs; side PDF; reading text from scanned pages (Tesseract).

0.913 (same branch): scan zoom/retake/sharper pages, floating side PDF rewritten (`ui/SidePdf.kt`), tabs behind `multiTabs` (off).

0.912 (branch `improve-0.910`, not merged or released): the three dots open `ui/WheelMenu.kt`; the calculator
is a floating window (`ui/CalcWindow.kt` frame, `ui/CalcKeys.kt` keys, `ui/Calculator.kt` screen and pages,
`ui/CalcState.kt`, typed input in `model/MathInput.kt`). Next: clean the code to shrink size.

0.911: calculator (`model/Calc.kt`, `model/CalcTools.kt`, `ui/Calculator.kt`, `ui/CalcPages.kt`);
menu buttons kept outside (`MenuPins`); night pages (`model/NightPage.kt`); accent colour; bottom bar
order; percent bar for long jobs.

## Waiting on the user
- Is the scanner good now?
- Not tried on a real device by us: blur threshold (`Sharpness.BLURRED`), hint timing, turning, tabs,
  side PDF, text reading speed, tablet layout, night pages, accent colours, bar order, graphing.

## Still not in the app
Large text, high contrast, certificate signatures, editing the PDF's own text.

## Testing without an Android SDK
Pure Kotlin in `core-ink/model` compiles with the Kotlin compiler jars in `/opt/gradle/lib`.
Everything else needs Actions > Build APK run by hand on the branch (publish unticked).

## Releasing (only when asked)
Actions > Build APK > Run workflow on `main` with `publish` ticked. Notes: RELEASE_NOTES.md.
Builds take about 25 minutes and run only by hand; PRs run unit tests only.
