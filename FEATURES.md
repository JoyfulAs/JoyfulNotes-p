# JoyfulNotes features

Version 0.915. Each update adds 0.001. (The list below was written at v0.873.)

Added in 0.908: typed writing on the page with styles and lists; document scanner to PDF with filters, ID card layout and searchable text; ruler moved and turned by fingers; icon menu; four pages to a row with ink; page number pad; chosen pen styles on the bar; in-app update download and daily check.

Changed in 0.909: live page outline in the scanner, swipe-through editing in Images to PDF, zoom while typing, redesigned Pages screens. Fully offline. The in-app update, Google scanner, searchable scan text and word look-up are removed; the scanner is now built in, and is reached from PDF tools. The sticky note button and text note window are gone; typed writing replaces them.

Added in 0.915: table totals, a table walk-through and easier row form; due-date reminders for To-do and Study plan tables; self-test with tape (green if known, red if not, review the misses); a copied piece sent onto the other open PDF; the second PDF back on phones; automatic backup to a chosen folder; floating bottom bar by default; one floating window at a time; a streak mark and a pen stroke through ticked tasks; a corner magnifier in the scanner; clearer Pages and Edit pages screens. Also: several PDF tool changes on one file before saving, a merge preview, adding an image to a PDF, and ink saved into the file itself.

Added in 0.914: structured tables as a kind of note (columns with types, sorting, filtering, grouping, table and card views, multi-page PDF and printing); calculator with every key, 2nd and simple keypads, no scrolling at any size, its own keys for Graph and Convert; hold the ruler or an added page to delete it; a floating second PDF on tablets that can take over all the tools; two pages side by side from the menu; the color picker reads the page.

Added in 0.913: zoom, retake and blur warning on scanned pages, sharper saved scans; the floating side PDF is a movable, resizable window; tabs are a setting, off by default.

Added in 0.912: the three dots open a wheel of six chosen buttons with every tool under More, color picker among them; the calculator is a movable, resizable window over the page with tabs, minimize, copy and insert.

Added in 0.911: scientific calculator with graphs, equations, matrices and statistics; menu buttons kept outside (at most 3); night pages; accent colour; bottom bar order; progress bar for long jobs; one smaller arm64 download.

Added in 0.910: tabs (70), side PDF (73-76), one-time hints (96), text reading from scanned pages, turning selected ink and typed text.

Rule: every slice adds its lessons to the in-app tutorial (app/src/main/java/app/inkpdf/ui/Tutorial.kt).

## Part 1: Reading and basic ink (1-19), built, waiting for your check

1. Open a PDF
2. Recent files
3. Delete a file from the list
4. Resume at last page
5. Scroll view
6. Swipe view
7. Fit width or fit page
8. Pinch and double-tap zoom
9. Page number box, next and previous
10. Page thumbnails
11. Right-to-left books
12. Pen: colour, width, opacity
13. Highlighter: colour, width, opacity
14. Eraser: whole line or part, size
15. Undo and redo
16. Ink saves automatically
17. Export PDF with ink
18. English and Arabic
19. Light and dark theme

## Part 2: Pens and drawing (20-30), built, waiting for your check

20. Pen types: ballpoint, fountain, calligraphy, brush, pencil, chisel tip
21. Tape to cover answers
22. Custom colour
23. Pen presets
24. Pen preview
25. Straighten lines
26. Hold to snap shapes
27. Palm guard
28. Low-latency ink
29. Select tool: move, resize, delete
30. Hide ink, or show highlights only

## Part 3: Text (31-38), built, waiting for your check

31. Search in document
32. Select and copy text
33. Read aloud
34. Look up a word (removed in 0.909: the app is offline)
35. Text view of a page
36. Snap highlights to text
37. Underline and strikethrough
38. Reading line

## Part 4: Notes (39-46), built, waiting for your check

39. Text boxes
40. Sticky notes
41. Signature
42. Voice notes
43. Notes and highlights list
44. Pin part of a page
45. Copy an area as an image
46. Fill in PDF forms

## Part 5: Pages and navigation (47-60), 57 to 60 built

47. Contents list
48. Bookmarks
49. Rotate pages
50. Delete pages
51. Extract pages
52. Move and reorder pages
53. Add blank or lined pages
54. Merge another PDF
55. Export only marked pages
56. Update the original file
57. Page scroll bar
58. Back to previous page
59. Double page view
60. Password-protected PDFs

## Part 6: Library (61-72), 61 to 69 built

61. Continue reading card
62. Search your books
63. Sort by recent, name, size or progress
64. List or grid with covers
65. Rename
66. Star
67. Folders
68. Filter books with notes
69. Clear all
70. Tabs for open books
71. Back up and restore notes
72. Backup reminder

## Part 7: Side PDF and screen (73-86), 78, 79, 81, 83, 84 and 86 built

73. Second PDF beside yours
74. Side by side or stacked, resizable
75. Side PDF transparency
76. Touch through the side PDF
77. Page colours: normal, sepia, night
78. Full screen, also on start
79. Zoom out in full screen
80. Collapsible top bar
81. Show or hide buttons (pen bar)
82. Reorder the bottom bar
83. Tutorial
84. About page
85. Speed info and hidden jump log (jump log built)
86. Each book remembers its own view (scroll or swipe, fit, page)

Done means the APK is built and you have confirmed the part works.
The web version's open-from-address box is hidden there, so it is not listed.

## Added by the Android prompt
87. Floating pen bar
88. Smoothing slider
89. Ruler and grid overlay
90. Two-finger undo, three-finger redo
91. Pinch dead zone and soft two-finger pan
92. Page peek thumbnail strip
93. Jump log
94. Study log, streak and focus timer
95. Bar position, accent colour, large text, high contrast, animation switch
96. One-time hints and tutorial
97. Import a backup from the web app
98. Room, DataStore and Hilt
99. Screen tests in Compose

## Added after slices 2 and 3 were asked for
100. Tape as a highlighter tip, striped in the highlighter colour, tap to reveal (built)
101. New colours from a colour picker; only your own can be deleted (built)
102. Pen tips shown as pictures (built)
103. Customizable pen bar: three sizes (each at most double the one before), colours, buttons (built)
104. Zoom lock (built)
105. About page with options and tutorial (built)

Also built from the list above: 87 to 93, and 98.

## Order of the remaining slices
1. Open and render: done in v0.869
2. Scroll, swipe, zoom: done in v0.870
3. Ink: done in v0.871
4. Saving (Room, DataStore, Hilt): done in v0.871
5. Start screen: done in v0.872 (study card and backup reminder added; 14-day chart and focus timer stay in slice 11)
6. Page edits: done in v0.872 (add blank, lined or from another PDF; delete with confirm; move by dragging; rotate; marks follow; original never changed)
7. Export: done in v0.873 (all pages or only pages with ink, share or save, one graphics state per opacity, fewer vertices)
8. Search, contents, bookmarks, notes: done in v0.873 (contents list, named bookmarks that follow page edits; search and notes list were already in)
9. Settings and themes: one settings screen and paper colours (white, sepia, grey) in 0.905; night pages, accent colour, large text and high contrast still to do
10. Tabs
11. Study log: done in v0.905 (14-day chart and focus timer)
12. Backup (export and restore exist since 0.872; web app import and tidy-up remain)
13. Polish and performance

Also in v0.873: restore a backup made by the web version (matched by file name), calmer scrolling (capped fling, two fingers move slowly only), hold a colour on the pen bar to change it.
