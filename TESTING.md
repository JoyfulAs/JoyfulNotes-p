# JoyfulNotes manual tests

Items marked (later) are not built yet.

## Automatic, on every build
A virtual Android 14 phone installs the release APK and checks, partly by counting pixels: drawings survive updating from 0.870, removing a book keeps its ink, the front buffer draws, the pen line appears in full, undo and redo, tape hides and reveals on tap, search, ink survives a restart, full screen and back, swipe view, page number entry, going back after a jump, a password PDF and the About page.

Not covered automatically: pinch, two and three finger taps, S Pen, and how things look.

## Smoke
- [ ] Open, draw, close, reopen: ink is still there
- [ ] Rotate the device in the middle of a stroke
- [ ] Force stop the app: ink is still there

## Start screen
- [ ] Sort by name, size, progress; grid and list
- [ ] Remove from list, then add again: ink returns
- [ ] Delete record: ink is gone
- [ ] Low-latency ink on: no flicker or doubled line

## Pen
- [ ] Each pen type and highlighter type, width, opacity, custom colour
- [ ] Undo and redo, eraser (whole line and part)
- [ ] Select: move, resize, recolour, delete
- [ ] Hold to snap shapes
- [ ] Palm resting on the screen, S Pen hover
- [ ] Ruler: move, turn, draw along it
- [ ] Tape: stripes, reveal, export
- [ ] New colour, delete it; ready colours have no cross
- [ ] Pen bar sizes: the second is at most double the first

## Navigation
- [ ] Pinch zoom; two-finger scroll without zooming
- [ ] Fast flings in scroll and swipe view
- [ ] Full screen, zoom out in it, lock zoom
- [ ] Two-finger tap undoes, three-finger tap redoes
- [ ] Scrub bar from page 1 to 400, go-back button
- [ ] Two pages side by side in landscape
- [ ] Tabs (later)

## Page editing (later)
- [ ] Add, delete, move, rotate; ink follows; export opens in another reader

## Big and awkward files
- [ ] 400 pages
- [ ] 200 MB
- [ ] Scanned PDF
- [ ] Password PDF asks for the password
- [ ] Damaged PDF shows a clear message
- [ ] File removed from the device shows as gone (later)

## Data safety
- [ ] Rename keeps ink
- [ ] Update over the previous version keeps everything
- [ ] Low storage
- [ ] Page editor: rotate, add blank and lined pages, add pages from another PDF, delete (Delete page, Confirm delete), hold and drag to move. Ink, notes follow. Try Arabic, a rotated page and a heavy-ink page by hand (the emulator test covers rotate, add, delete and move on a plain file)
- [ ] Study card: minutes and pages move while reading, stop when idle for 90 s
- [ ] Backup: menu, Back up everything, Restore a backup; banner Later hides it for 3 days
- [ ] Wipe and restore on a second device

## Language and access
- [ ] Arabic, right to left, on every screen
- [ ] TalkBack reads every button
- [ ] Large text, high contrast (later)

## Performance (later, with Speed info)
- [ ] Frame rate, memory and export time

## Devices
- [ ] One small phone, one tablet, Android 8 and the newest version

## 0.873
- [ ] Export: all pages and only pages with ink; Share and Save to a folder; open the file in another reader; try a page with many strokes
- [ ] Contents tab on a PDF that has a contents list; Bookmarks: add, rename, delete, move a page and check it follows
- [ ] Restore the web backup: books already added get ink, notes, bookmarks, place; add the others and check on open
- [ ] Scroll: small drags stay small, fast flicks go both ways, two fingers never glide
- [ ] Hold a colour on the pen bar and pick any new colour

## PDF tools
- [ ] Images to PDF: the picker shows a grid of photos, newest first; tapping numbers them in order; the album menu filters; select all works; "Import (N)" adds them as pages in that order
- [ ] Images to PDF: Android 13 and newer asks to allow photos; "Pick photos myself" still opens the system picker
- [ ] Compress: before choosing a level, the dialog shows the file's size now
- [ ] Compress: the result shows Before, After and how much was saved; Save then asks where to keep it, Discard deletes it
- [ ] Compress a 50 MB picture-heavy book: far smaller than before, text still selectable and searchable, pages look right
- [ ] Compress a PDF with transparent pictures (stickers, logos): no black boxes around them
- [ ] Compress a PDF that is only text: says it is already about as small as it can get
- [ ] PDF to Images, Extract PDF images, Images to PDF on a 40 page file: finish noticeably faster than before; JPEGs inside the PDF come out as .jpg files


## Phone and tablet layout
Check each on a phone (portrait) and a tablet (portrait and landscape):
- PDF tools: tiles are two across on a phone and five or six on a tablet, centred, never one thin row.
- Home library: grid shows 2 covers on a phone and more on a tablet; list view becomes two columns on a wide tablet; the Welcome page stays a centred column.
- Photo picker: about three photos across on a phone, more on a tablet.
- File lists, About and the tutorial stay a readable width on a tablet.
- Images to PDF: the five buttons under each page are easy to tap and none are cut off.

## Pen bar styles and ruler
- With the pen chosen, the top bar shows five pen styles drawn as their lines; tapping one switches the pen style. With the highlighter it shows Highlighter, Chisel tip and Tape.
- The pen and highlighter buttons are no longer on the bar (the toolbar has them). With the eraser chosen the bar shows them as the way back.
- The eraser button on the bar toggles between eraser and pen.
- Turn on "Ruler" under "Customize the top bar": the bar shows a ruler icon that lights up when the ruler is on.

## 0.915 (latest)
- Calculator: on an empty line press the power key. Two places appear; type the number, press the right arrow, type the power.
- Compress a file from the reader and from PDF tools. Check the sizes shown in MB and the preview.

## 0.915
- [ ] Change a pen colour and a highlighter colour (hold a dot), close the app, open another PDF: both are kept
- [ ] Hold a part of a table and choose a colour; turn on reminders; close and reopen the table
- [ ] Table Preview tab shows the printed pages
- [ ] Two pages side by side meet with no gap; writing works on both
- [ ] Second PDF picker lists covers and no tables
- [ ] Table: the walk-through appears once; totals match by hand, on screen and on the printed page
- [ ] To-do table with a date for tomorrow: a reminder arrives around 9; ticking the row stops it
- [ ] Cover two answers with tape, Self-test: green and red stay after reopening; review only the misses
- [ ] Two PDFs open: copy a piece and put it on the other one; on a phone too
- [ ] Choose a backup folder, leave the app, and find the backup file there
- [ ] With one floating window open, open another: it asks, then minimizes the first
- [ ] Edit pages: arrows move the chosen page, in English and Arabic; added pages are marked
- [ ] Scanner: drag a corner with the magnifier, then "Find the page"

## 0.910
- [ ] Scan a workbook page on a blanket: the whole page is outlined, not a box printed on it
- [ ] Scan while moving the phone: the shot is taken again; Done works at any moment
- [ ] Select typed text: turn it with two fingers and with the handle; reopen and export
- [ ] Each hint appears once: after the first line, after a second line, on first pen touch, on first bar colour tap
- [ ] Images to PDF swipe view: Cut, drag, Done; swiping is off while cutting
- [ ] Tabs: open two books, switch, close the current one
- [ ] Second PDF (tablet only): move, resize, minimize, turn pages, see-through, touch through, turn the tablet. "Use tools here": write, type, select, ruler, undo, compress; Done and Back hand the tools back; both files keep their ink
- [ ] Two pages: scroll and swipe, a note with one page, an Arabic book, phone and tablet
- [ ] Scan: pinch and double tap a page, retake one, save and compare the small print
- [ ] Tabs: none by default; switch them on in Settings and open two books
- [ ] Text view on a scanned page: read the words, Arabic and English, in flight mode
- [ ] Pages pop-up on a tablet, portrait and landscape
- [ ] Two pages: the shadow at the spine, in day and night paper, both directions
- [ ] An Arabic-named PDF opens right to left; changing direction asks, and stays after reopening
- [ ] Streak card: same height as before, with dots for the first week (100-day doodle: do not peek)
- [ ] Write on a PDF, close it, open the file in another app: the ink is there and can be erased; the name is unchanged
- [ ] Open that file again in JoyfulNotes: same book, ink still editable
- [ ] Phone: tools at the foot upright; sideways at the left, then the right; English and Arabic
- [ ] PDF tools: add a picture as page 1 (full page, no white border); delete and turn pages by tapping them
- [ ] PDF tools: compress, rotate and add an image on one file, preview, save new, then save over the old one

## 0.911
- Calculator: open it from the wheel. Move, resize, make larger, minimize and close it; the page, zoom and ink must not change. Try sin(30), √(-4), an equation, a graph and a list of numbers, in English and Arabic, upright and sideways.
- Insert into page: with and without a text box open.
- Wheel: hold a button under More to put it in the circle (6) or keep it outside (one; choosing another takes its place). Zoom in: the lock sits below them.
- Floating bottom bar (Settings, Room for the page): the last page scrolls clear of it, on a phone and a tablet, upright and sideways.
- Settings: Night paper (write with black ink and highlight), each accent colour, and reorder the bottom bar.
- Compress a large PDF: the bar should move from 0 to 100%.

- Tables: on a tablet, New note, Table. Type across cells with the keyboard's Next, drag a column edge, add a choice column and a date column, print a table wider than the sheet and longer than one page, in English and Arabic.
- [ ] Saving a scan, export, picture, backup or changed PDF drops in a bright card; writing and leaving the book shows none
- [ ] Merge PDF: every page is shown in order, files can be moved or left out, a locked file holds Join back, nothing is joined before Join
- [ ] Keep compressed, then write: the file you imported stays uncompressed; a copy appears in Documents/JoyfulNotes
- [ ] A digitally signed PDF keeps its signature after writing on it (the ink goes to a copy)
- [ ] Reinstall, choose the old backup folder: the old automatic backups are still there beside the new ones
- [ ] Write in a PDF, remove it from the shelf, add it again: same bookmarks, star and ink
- [ ] With two files open, write in one then at once in the other: both files get their ink
- [ ] Pen settings, Customize the top bar: the bar is right above the choices, whole, and changes at once
