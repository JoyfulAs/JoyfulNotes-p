# JoyfulNotes

Read PDFs and mark them up on Android. Kotlin and Jetpack Compose.

## Install
1. Open **Releases** and download `JoyfulNotes.apk` on your phone or tablet (Android 8 or newer).
2. Open the file and allow installing from this source.

Updates install over the old version and keep your notes, because every release is signed with the same key. In the app, open **Settings** from the start screen and tap **Get new versions** to open this page in your browser.

## Building
Builds run only when started by hand: **Actions > Build APK > Run workflow**. Tick `publish` to also create a release (main branch only). The signing key lives in repository secrets; see SIGNING.md. The emulator test is advisory and does not fail the run.

## In this version
Open PDFs, recent files, scroll and swipe view, fit width or page, zoom, pen, highlighter,
eraser (whole line or part), undo and redo, ink saved automatically, export with ink,
page thumbnails, right-to-left books, Arabic and English, light and dark.

Pen types, tape, custom colours, presets, straighten and shape snapping, palm guard, select tool,
hide ink. Search, select and copy, read aloud, text view, underline, reading line.
Text and sticky notes, signature, voice notes, pinned pieces, copy as image, form filling.

Notes and tables with totals and due-date reminders, document scanner, a second PDF beside the first, self-test with tape, automatic backup to a folder, and a choice of light and dark looks.

PDF tools: merge, compress (four levels, with size before and after), images to PDF (photo grid), PDF to images, extract images, protect, unlock, rotate, remove, extract and rearrange pages. Layouts adapt to phones and tablets.

## Not yet ported from the web version
See FEATURES.md. Manual tests are in TESTING.md, design in ARCHITECTURE.md.

## Privacy
The app has no internet permission, so it cannot send anything. It contains no Google Play services, analytics or cloud backup. Things outside the app are still outside its control: the keyboard, the camera app, the speech engine, and any app you share a file with.
