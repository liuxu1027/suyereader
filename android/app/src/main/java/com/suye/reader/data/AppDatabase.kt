package com.suye.reader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.suye.reader.model.AnnotationEntity
import com.suye.reader.model.BookEntity
import com.suye.reader.model.ComicViewMode
import com.suye.reader.model.MarginPreset
import com.suye.reader.model.PageLayoutMode
import com.suye.reader.model.ReaderFontFamily
import com.suye.reader.model.ReaderSettings
import com.suye.reader.model.ThemeMode
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastReadAt DESC")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Query("UPDATE books SET title = :title, author = :author WHERE id = :bookId")
    suspend fun updateMetadata(bookId: String, title: String, author: String)

    @Query("UPDATE books SET progress = 0, currentUnitIndex = 0, currentOffset = 0 WHERE id = :bookId")
    suspend fun resetProgress(bookId: String)

    @Query("UPDATE books SET progress = :progress, currentUnitIndex = :unitIndex, currentOffset = :offset, totalUnits = :totalUnits, lastReadAt = :lastReadAt WHERE id = :bookId")
    suspend fun updateProgress(
        bookId: String,
        progress: Int,
        unitIndex: Int,
        offset: Int,
        totalUnits: Int,
        lastReadAt: Long
    )

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteById(bookId: String)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeForBook(bookId: String): Flow<List<AnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(annotation: AnnotationEntity)

    @Query("UPDATE annotations SET note = :note, colorKey = :colorKey WHERE id = :id")
    suspend fun updateNoteAndColor(id: String, note: String?, colorKey: String)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM annotations WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: String)
}

@Database(
    entities = [BookEntity::class, AnnotationEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun annotationDao(): AnnotationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN currentOffset INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "suye_reader.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("suye_reader_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): ReaderSettings {
        val theme = runCatching {
            ThemeMode.valueOf(prefs.getString("theme", ThemeMode.DAY.name) ?: ThemeMode.DAY.name)
        }.getOrDefault(ThemeMode.DAY)
        val font = runCatching {
            ReaderFontFamily.valueOf(
                prefs.getString("fontFamily", ReaderFontFamily.SERIF.name) ?: ReaderFontFamily.SERIF.name
            )
        }.getOrDefault(ReaderFontFamily.SERIF)
        val margin = runCatching {
            MarginPreset.valueOf(
                prefs.getString("marginPreset", MarginPreset.MEDIUM.name) ?: MarginPreset.MEDIUM.name
            )
        }.getOrDefault(MarginPreset.MEDIUM)
        val pageLayout = runCatching {
            PageLayoutMode.valueOf(
                prefs.getString("pageLayout", PageLayoutMode.PAGINATED.name) ?: PageLayoutMode.PAGINATED.name
            )
        }.getOrDefault(PageLayoutMode.PAGINATED)
        val comicMode = runCatching {
            ComicViewMode.valueOf(
                prefs.getString("comicViewMode", ComicViewMode.SINGLE.name) ?: ComicViewMode.SINGLE.name
            )
        }.getOrDefault(ComicViewMode.SINGLE)

        return ReaderSettings(
            theme = theme,
            fontFamily = font,
            fontSizeSp = prefs.getFloat("fontSizeSp", 18f),
            lineHeightMultiplier = prefs.getFloat("lineHeight", 1.75f),
            paragraphSpacingDp = prefs.getFloat("paragraphSpacingDp", 14f),
            marginPreset = margin,
            firstLineIndent = prefs.getBoolean("firstLineIndent", false),
            pageLayout = pageLayout,
            comicViewMode = comicMode,
            volumeKeyTurnPage = prefs.getBoolean("volumeKeyTurnPage", true),
            keepScreenOn = prefs.getBoolean("keepScreenOn", false),
            brightness = prefs.getFloat("brightness", 1f),
            ttsRate = prefs.getFloat("ttsRate", 1.0f),
            ttsPitch = prefs.getFloat("ttsPitch", 1.0f),
            ttsSleepMinutes = 0,
            ttsStopAfterChapter = prefs.getBoolean("stopAfterChapter", false),
            ttsEnginePackage = prefs.getString("ttsEnginePackage", "") ?: "",
            ttsVoiceName = prefs.getString("ttsVoiceName", "") ?: "",
            bookshelfGridView = prefs.getBoolean("bookshelfGridView", true)
        )
    }

    fun saveSettings(settings: ReaderSettings) {
        prefs.edit()
            .putString("theme", settings.theme.name)
            .putString("fontFamily", settings.fontFamily.name)
            .putFloat("fontSizeSp", settings.fontSizeSp)
            .putFloat("lineHeight", settings.lineHeightMultiplier)
            .putFloat("paragraphSpacingDp", settings.paragraphSpacingDp)
            .putString("marginPreset", settings.marginPreset.name)
            .putBoolean("firstLineIndent", settings.firstLineIndent)
            .putString("pageLayout", settings.pageLayout.name)
            .putString("comicViewMode", settings.comicViewMode.name)
            .putBoolean("volumeKeyTurnPage", settings.volumeKeyTurnPage)
            .putBoolean("keepScreenOn", settings.keepScreenOn)
            .putFloat("brightness", settings.brightness)
            .putFloat("ttsRate", settings.ttsRate)
            .putFloat("ttsPitch", settings.ttsPitch)
            .putBoolean("stopAfterChapter", settings.ttsStopAfterChapter)
            .putString("ttsEnginePackage", settings.ttsEnginePackage)
            .putString("ttsVoiceName", settings.ttsVoiceName)
            .putBoolean("bookshelfGridView", settings.bookshelfGridView)
            .apply()
    }
}
