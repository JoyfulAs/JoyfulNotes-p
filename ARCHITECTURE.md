# JoyfulNotes architecture

## Modules
| Module | Holds | State |
|---|---|---|
| `app` | Activity, view model, Compose screens | built |
| `core-ink` | Ink, notes, geometry, shape fit, text model, Android canvas painter | built |
| `core-pdf` | pdfium rendering and text, PdfBox export and forms, render queue | built |
| `data` | Room and DataStore | with the saving slice |
| `feature-*` | Library, reader, study | split out as each slice lands |

## PDF engine
pdfium (`io.legere:pdfiumandroid`) for rendering, text and contents, because it is Apache-2.0 while MuPDF is AGPL; PdfBox-Android for writing files.

## Planned Room schema
- `books(id, name, uri, size, addedAt, lastOpened, thumbnail, star, folder, pageCount, gone, lastPage, viewSettings)`
- `strokes(id, bookId, page, color, width, opacity, type, ruler, points BLOB)`
- `notes(id, bookId, page, type, x, y, width, size, color, text, data, audio)`
- `bookmarks(id, bookId, page, name)`
- `tabs(bookId, position)`
- `page_ops(id, bookId, seq, type, fromPage, toPage, degrees)`
- `jump_log(id, bookId, at, fromPage, toPage, context)`, capped at 80
- `study_days(day, seconds)` and `study_pages(day, bookId, page)`
- Settings and pen presets live in DataStore.

Ink, notes and library details are JSON files today. The saving slice moves them into Room with a one-time import, so nothing is lost on update.

## Saving (from 0.871)
Room: `books` and `page_marks` (one row per page, packed by `Codec`). Settings in DataStore. Hilt wires them. Files from older versions are copied into the database once and left in place. Bookmarks, tabs and the study log get tables, with migrations, in their slices.

## Page edits and study log (from 0.872)
Room version 2: `books.plan` (edited page order, empty while unedited), `study_days`, `study_pages`; migrated from 1 and tested by the upgrade step in CI. The original `books/<id>.pdf` is never changed. `Pages` (pure) holds the plan and remaps ink, notes and the viewed page for each edit; `PageBuilder` (PdfBox) writes `books/<id>.pages-<hash>` from the plan, the old file is deleted after the database transaction. Form fill reads and flattens the edited file. Backup is one JSON (`Backup`), without the PDFs.
