# UX/UI handoff

Branch: `ui-ux-improvements`
Base: current `main` at the time this branch was created.

## Changes made

- Library search now has a search icon, a clear button, and a keyboard Search action.
- Library empty states explain whether the search, starred filter, notes filter, or folder has no results, and offer a one-tap reset.
- The library count reflects the filtered results.
- Bulk removal is labelled as removing imported PDFs and requires a confirmation dialog. The dialog explains that original files, saved ink, and app-created notes are preserved.
- New-note defaults and the note badge follow the selected app language.
- Rename and folder dialogs have labelled text fields.
- PDF tool file lists show their order, explain top-to-bottom processing, and allow removing an accidentally selected file.
- PDF tool input fields reset when the selected file list changes.
- The page editor explains that original PDF pages are protected; its delete confirmation identifies the exact added page.
- The reader toolbar gives the active tool a visible background and exposes its selected state to accessibility services.

## Review notes for Claude

- Review the new Compose code for compilation and small-screen/landscape layout issues.
- Check Arabic right-to-left rendering for the new search and dialogs.
- Confirm the multi-file remove/reorder controls remain usable with long filenames.
- Preserve current app behavior and color palette; avoid broad refactors.
- No app version bump was made. Apply the next version increment once the intended changes are integrated for a release.

## Automation restriction

Do not trigger, rerun, or otherwise consume GitHub Actions for this branch or its merge. No APK build was requested. Build/test only through a non-Actions local workflow, or wait for fresh explicit permission before using Actions.

## Additional UX pass

- Settings are grouped into Appearance, Reading and navigation, Writing and touch, and Page background.
- Theme selection now exposes System, Light, and Dark instead of forcing a Light/Dark choice.
- Setting rows expose switch semantics and have one consistent tap target.
- Device file browsing searches both filenames and parent-folder names.
- The file picker explains permissions based on the requested file type and avoids the inaccurate PDF-only explanation in image/tool flows.
- Empty file searches have a clear recovery action; multi-file selection can be cleared without tapping every selected row.
- Reader document search responds to the keyboard Search action and explains an empty results list.

## Additional review checks

- Verify System theme follows the device after changing the preference.
- Verify selection clearing and folder-name search in both single-file and multi-file picker modes.
- Verify empty search states in English and Arabic, including RTL alignment.
- Confirm the permission copy is correct for PDF, image, and other tool file types.
- Check the reader search field with the on-screen keyboard on narrow screens.
