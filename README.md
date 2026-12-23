# JoyfulNotes

Read PDFs and mark them up on Android. Kotlin and Jetpack Compose.

## Install
1. Open **Releases** and download `JoyfulNotes.apk` on your phone or tablet (Android 8 or newer).
2. Open the file and allow installing from this source.

Updates install over the old version and keep your notes, because every release is signed with the same key. In the app, open **Settings** from the start screen and tap **Check for updates**.

## Building
Builds run only when started by hand: **Actions > Build APK > Run workflow**. Tick `publish` to also create a release (main branch only). The signing key lives in repository secrets; see SIGNING.md. The emulator test is advisory and does not fail the run.

## In this version
Open PDFs, recent files, scroll and swipe view, fit width or page, zoom, pen, highlighter,
eraser (whole line or part), undo and redo, ink saved automatically, export with ink,
page thumbnails, right-to-left books, Arabic and English, light and dark.

Pen types, tape, custom colours, presets, straighten and shape snapping, palm guard, select tool,
hide ink. Search, select and copy, read aloud, look up, text view, underline, reading line.
Text and sticky notes, signature, voice notes, pinned pieces, copy as image, form filling.

PDF tools: merge, compress (four levels, with size before and after), images to PDF (photo grid), PDF to images, extract images, protect, unlock, rotate, remove, extract and rearrange pages. Layouts adapt to phones and tablets.

## Not yet ported from the web version
See FEATURES.md. Manual tests are in TESTING.md, design in ARCHITECTURE.md.

## Privacy
Files and ink stay on the device. The update check asks GitHub for the newest release (by hand, or daily if you turn that on) and sends nothing about you. The document scanner and text reader are Google's ML Kit: pictures are processed on the phone, Google Play services downloads the models, and the libraries send Google usage and performance diagnostics.
