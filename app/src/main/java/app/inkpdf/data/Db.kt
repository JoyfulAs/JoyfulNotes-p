package app.inkpdf.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** A book the reader has opened. [hidden] books were removed from the list but keep their ink. */
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val uri: String,
    val size: Long,
    val added: Long,
    val opened: Long,
    val page: Int,
    val pages: Int,
    val rtl: Boolean,
    val starred: Boolean,
    val folder: String,
    val hidden: Boolean,
    val swipe: Boolean?,
    val fitPage: Boolean?,
    /** The edited page order; empty while the pages are as in the file. */
    @ColumnInfo(defaultValue = "") val plan: String = "",
    @ColumnInfo(defaultValue = "0") val isNote: Boolean = false,
)

/** Everything drawn or written on one page. */
@Entity(tableName = "page_marks", primaryKeys = ["bookId", "page"])
class PageEntity(val bookId: String, val page: Int, val strokes: ByteArray, val notes: ByteArray)

/** Reading time on one day, counted from 1970. */
@Entity(tableName = "study_days")
class StudyDay(@PrimaryKey val day: Long, val seconds: Int)

@Entity(tableName = "study_pages", primaryKeys = ["day", "bookId", "page"])
class StudyPage(val day: Long, val bookId: String, val page: Int)

/** A named place in a book; one per page. */
@Entity(tableName = "bookmarks", primaryKeys = ["bookId", "page"])
class BookmarkEntity(val bookId: String, val page: Int, val name: String, val added: Long)

class ShelfRow(@Embedded val book: BookEntity, val marked: Boolean)

class DayPages(val day: Long, val pages: Int)

@Dao
interface InkDao {
    @Query(
        "SELECT books.*, EXISTS(SELECT 1 FROM page_marks WHERE bookId = books.id) AS marked " +
            "FROM books WHERE hidden = 0 ORDER BY opened DESC"
    )
    fun shelf(): Flow<List<ShelfRow>>

    @Query("SELECT * FROM books")
    suspend fun allBooks(): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun book(id: String): BookEntity?

    @Upsert
    suspend fun save(book: BookEntity)

    @Query("UPDATE books SET name = :name, starred = :starred, folder = :folder WHERE id = :id")
    suspend fun describe(id: String, name: String, starred: Boolean, folder: String)

    @Query("UPDATE books SET page = :page, rtl = :rtl, swipe = :swipe, fitPage = :fitPage WHERE id = :id")
    suspend fun position(id: String, page: Int, rtl: Boolean, swipe: Boolean, fitPage: Boolean)

    @Query("UPDATE books SET `plan` = :plan, pages = :pages, page = :page WHERE id = :id")
    suspend fun arrange(id: String, plan: String, pages: Int, page: Int)

    @Query("UPDATE books SET hidden = 1 WHERE id = :id")
    suspend fun hide(id: String)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM page_marks WHERE bookId = :bookId")
    suspend fun pages(bookId: String): List<PageEntity>

    @Upsert
    suspend fun put(page: PageEntity)

    @Query("DELETE FROM page_marks WHERE bookId = :bookId AND page = :page")
    suspend fun clearPage(bookId: String, page: Int)

    @Query("DELETE FROM page_marks WHERE bookId = :bookId")
    suspend fun clearPages(bookId: String)

    @Query("SELECT * FROM study_days")
    fun studyDays(): Flow<List<StudyDay>>

    @Query("SELECT day, COUNT(*) AS pages FROM study_pages GROUP BY day")
    fun studyPageCounts(): Flow<List<DayPages>>

    @Query("SELECT * FROM study_days")
    suspend fun allDays(): List<StudyDay>

    @Query("SELECT * FROM study_pages")
    suspend fun allStudyPages(): List<StudyPage>

    @Query("SELECT seconds FROM study_days WHERE day = :day")
    suspend fun seconds(day: Long): Int?

    @Upsert
    suspend fun put(day: StudyDay)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seen(page: StudyPage)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY page")
    suspend fun bookmarks(bookId: String): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks")
    suspend fun allBookmarks(): List<BookmarkEntity>

    @Upsert
    suspend fun put(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND page = :page")
    suspend fun unmark(bookId: String, page: Int)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId")
    suspend fun clearBookmarks(bookId: String)
}

@Database(
    entities = [BookEntity::class, PageEntity::class, StudyDay::class, StudyPage::class, BookmarkEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class InkDb : RoomDatabase() {
    abstract fun dao(): InkDao

    companion object {
        /** 0.872: edited page order and the study log. */
        val FROM_1 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `plan` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `study_days` " +
                        "(`day` INTEGER NOT NULL, `seconds` INTEGER NOT NULL, PRIMARY KEY(`day`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `study_pages` (`day` INTEGER NOT NULL, `bookId` TEXT NOT NULL, " +
                        "`page` INTEGER NOT NULL, PRIMARY KEY(`day`, `bookId`, `page`))"
                )
            }
        }

        /** 0.873: bookmarks. */
        val FROM_2 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (`bookId` TEXT NOT NULL, `page` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, `added` INTEGER NOT NULL, PRIMARY KEY(`bookId`, `page`))"
                )
            }
        }

        /** Adds the library badge for PDFs created from the new-note action. */
        val FROM_3 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `isNote` INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
