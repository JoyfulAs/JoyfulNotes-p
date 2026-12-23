# Handoff, 2026-12-23 (delete this file before merging)

Branch `fully-offline`, PR #4. Not merged, not released. The user tested the earlier 0.909 build
and said it is not release ready. Do not merge or publish until they ask.

## Done and built before this round
Offline app (no INTERNET permission, no Google libraries, no cloud backup), own scanner,
"Scan to PDF" in PDF tools. Run 51302927033 passed.

## Changed in the last commit: NOT compiled, NOT tested
User's requests after testing, and what was done:
1. Scan opens the camera at once (no chooser). Done.
2. Crop confirm button out of reach: crop is now a full screen, not a dialog, with bottom padding.
   Check it draws above the scan screen.
3. Camera button removed from the home page. Done.
4. New note "Custom" colour uses the pen's colour picker (AddColor). Done.
5. "Write" should show in PDFs instead of "note": only the English label "Type" became "Write".
   The Arabic label was already "كتابة", so the place the user means may not be found. Check.
6. Old note window must go; mic and signature open only their own part. Done: sticky button removed,
   window holds only signature or voice. Unclear whether "Notes" tab in Pages and home "New note"
   should also go: ask the user.
7. Typing box too far right in Arabic: now positioned from the left edge. Verify.
8. Better ruler icon: now a set square (ui/Icons.kt). Looks crowded at small size; consider another.

tools/smoke.py scanner section was rewritten and has never run.

## Next
Run the PR unit tests and `apk.yml` on this branch, fix failures, check items above, then give
the user the APK link (the session could not download build artifacts).
