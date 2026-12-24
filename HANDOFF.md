# Handoff, 2026-12-23 (delete this file before merging)

Branch `fully-offline`, PR #4. Not merged, not released. The user tested the earlier 0.909 build
and said it is not release ready. Do not merge or publish until they ask.

## Done and built before this round
Offline app (no INTERNET permission, no Google libraries, no cloud backup), own scanner,
"Scan to PDF" in PDF tools. Run 51302927033 passed.

## Changes after testing: built and tested (run 51433366707, smoke test passed)
User's requests after testing, and what was done:
1. Scan opens the camera at once (no chooser). Done.
2. Crop confirm button out of reach: crop is now a full screen, not a dialog, with bottom padding.
   Check it draws above the scan screen.
3. Camera button removed from the home page. Done.
4. New note "Custom" colour uses the pen's colour picker (AddColor). Done.
5. The PDF tool is labelled "Type" (user asked for it back on 2026-12-23). Done.
6. Old note window must go; mic and signature open only their own part. Done: sticky button removed,
   window holds only signature or voice. Unclear whether "Notes" tab in Pages and home "New note"
   should also go: ask the user.
7. Typing box too far right in Arabic: now positioned from the left edge. Verify.
8. Better ruler icon: now a set square (ui/Icons.kt). Looks crowded at small size; consider another.

Still unchecked by eye: Arabic typing box position, ruler icon at real size.

## Next
Wait for the user's feedback on the APK from run 51433366707 (artifact expires after 1 day).

## 2026-12-24
Pages and Edit pages are full screens, 4 per row; the Notes tab is removed. The view zooms out while
typing. Build and smoke test passed (run 51445576824). Not checked by eye, and not on a tablet.
Merge and release only after the user approves.

Later on 2026-12-24: live scanner camera (CameraX, CAMERA permission), better page detection, swipe-through editor in Images to PDF, typing zooms in, new tutorial slide. Run 51452335053 passed. Not checked by eye; the image pager has no automated test. Waiting for approval.

Later: edge-based page finding (Edges.kt), stillness/focus before auto capture, fonts for typing (assets in core-ink), Pages and Edit pages are bottom sheets again. Run 51532183412 passed. Scanner not tried on real paper. Waiting for approval.
