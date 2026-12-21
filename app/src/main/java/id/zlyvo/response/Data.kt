package id.zlyvo.response

import android.content.Context
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@kotlinx.serialization.Serializable
@Entity
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val reply: String,
    val exact: Boolean = false,
    @ColumnInfo(defaultValue = "''") val name: String = "",
    @ColumnInfo(defaultValue = "''") val trigger: String = "",
    @ColumnInfo(defaultValue = "''") val api: String = "",
    @ColumnInfo(defaultValue = "''") val allow: String = "",
    @ColumnInfo(defaultValue = "''") val deny: String = "",
    @ColumnInfo(defaultValue = "0") val priority: Int = 0,
    @ColumnInfo(defaultValue = "0") val cooldown: Int = 0,
    @ColumnInfo(defaultValue = "1") val groups: Boolean = true,
    @ColumnInfo(defaultValue = "1") val personal: Boolean = true,
    @ColumnInfo(defaultValue = "0") val sensitive: Boolean = false,
    @ColumnInfo(defaultValue = "''") val approvedFor: String = "",
    val enabled: Boolean = true,
    @ColumnInfo(defaultValue = "0") val savedContacts: Boolean = false
)

@Entity(indices = [Index("chat")])
data class History(
    @PrimaryKey val fingerprint: String,
    val chat: String,
    val business: Boolean,
    val keyword: String,
    val time: Long,
    val sent: Boolean
)

@Entity
data class Event(
    @PrimaryKey val id: String,
    val time: Long,
    val status: String,
    val command: String = "",
    val api: String = "",
    val duration: Long = 0
)

// Only hashed identifiers and timestamps survive a log reset.
@Entity
data class ReplyGuard(@PrimaryKey val id: String, val time: Long)

@Dao
interface ReplyDao {
    @Query("UPDATE Rule SET api='AI', approvedFor='AI' WHERE api=:old AND approvedFor=:old")
    suspend fun upgradeLink(old: String)

    @Query("UPDATE Rule SET enabled=0, approvedFor='' WHERE api <> ''")
    suspend fun unlinkAi()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(event: Event): Long

    @Query("SELECT EXISTS(SELECT 1 FROM ReplyGuard WHERE id = :id)")
    suspend fun guarded(id: String): Boolean

    @Transaction
    suspend fun acceptIncoming(event: Event): Boolean = !guarded(event.id) && add(event) != -1L

    @Query("INSERT OR REPLACE INTO ReplyGuard SELECT id, time FROM Event WHERE status = 'INCOMING' AND time >= :since")
    suspend fun preserveRecent(since: Long)

    @Query("INSERT OR REPLACE INTO ReplyGuard SELECT 'chat:' || chat, MAX(time) FROM History WHERE time >= :since GROUP BY chat")
    suspend fun preserveCooldown(since: Long)

    @Query("DELETE FROM ReplyGuard WHERE time < :cutoff OR (id NOT LIKE 'chat:%' AND time < :recent)")
    suspend fun expireGuards(cutoff: Long, recent: Long)

    @Query("DELETE FROM Event")
    suspend fun deleteEvents()

    @Query("DELETE FROM History")
    suspend fun deleteHistory()

    @Transaction
    suspend fun clearLogs(now: Long) {
        // Notifications can be 30s ahead of the device clock and stay fresh for 120s.
        expireGuards(now - 86_400_000L, now - 150_000L)
        preserveRecent(now - 150_000L)
        preserveCooldown(now - 86_400_000L)
        deleteEvents()
        deleteHistory()
    }

    @Query("SELECT * FROM Event ORDER BY time DESC, rowid DESC LIMIT 500")
    fun events(): Flow<List<Event>>

    @Query("SELECT status, COUNT(*) AS total FROM Event GROUP BY status")
    fun counts(): Flow<List<Count>>

    @Query("DELETE FROM Event WHERE time < :before")
    suspend fun clean(before: Long)

    @Query("SELECT * FROM Rule ORDER BY priority DESC, id")
    fun rules(): Flow<List<Rule>>

    @Insert suspend fun insertAll(rules: List<Rule>)
    @Upsert suspend fun save(rule: Rule)
    @Delete suspend fun delete(rule: Rule)

    @Query("SELECT * FROM History ORDER BY time DESC LIMIT 200")
    fun history(): Flow<List<History>>

    @Query("SELECT MAX(time) FROM (SELECT time FROM History WHERE chat=:chat UNION ALL SELECT time FROM ReplyGuard WHERE id = 'chat:' || :chat)")
    suspend fun lastSent(chat: String): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM History WHERE fingerprint=:key)")
    suspend fun seen(key: String): Boolean

    @Query("UPDATE History SET sent=1 WHERE fingerprint=:key")
    suspend fun markSent(key: String)

    @Insert suspend fun record(item: History)

    @Query("DELETE FROM History WHERE time < :before")
    suspend fun prune(before: Long)
}

data class Count(val status: String, val total: Int)

val upgrade = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Rule ADD COLUMN `name` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `trigger` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `api` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `allow` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `deny` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `priority` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `cooldown` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `groups` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `personal` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE Rule ADD COLUMN `sensitive` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE Event (id TEXT NOT NULL PRIMARY KEY, time INTEGER NOT NULL, status TEXT NOT NULL, command TEXT NOT NULL, api TEXT NOT NULL, duration INTEGER NOT NULL)")
    }
}

// In v3.0 an API rule could only be saved after accepting its disclosure.
val migrateConsent = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Rule ADD COLUMN approvedFor TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE Rule SET approvedFor = api WHERE api <> ''")
    }
}

val migrateChat = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE Rule SET enabled=0, approvedFor='', api='unlinked' WHERE api <> ''")
    }
}

val migrateGuards = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE ReplyGuard (id TEXT NOT NULL PRIMARY KEY, time INTEGER NOT NULL)")
    }
}

val migrateContacts = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Rule ADD COLUMN savedContacts INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [Rule::class, History::class, Event::class, ReplyGuard::class], version = 6, exportSchema = false)
abstract class ReplyDatabase : RoomDatabase() {
    abstract fun dao(): ReplyDao

    companion object {
        private var instance: ReplyDatabase? = null

        @Synchronized fun open(context: Context): ReplyDao {
            val database = instance ?: Room.databaseBuilder(
                context.applicationContext, ReplyDatabase::class.java, "response.db"
            ).addMigrations(upgrade, migrateConsent, migrateChat, migrateGuards, migrateContacts).build().also { instance = it }
            return database.dao()
        }
    }
}

private val Context.store by preferencesDataStore("settings")
private val running = booleanPreferencesKey("running")
private val delaySeconds = intPreferencesKey("delay")
private val themeChoice = intPreferencesKey("theme")
private val themeModeKey = stringPreferencesKey("theme_mode")
private val systemFontKey = booleanPreferencesKey("system_font")
private val cardShapeKey = stringPreferencesKey("card_shape")
private val textScaleKey = intPreferencesKey("text_scale")

internal fun legacyThemeMode(value: Int) = when (value) {
    1 -> "light"
    2 -> "dark"
    else -> "system"
}

internal fun legacyThemeCode(mode: String) = when (mode) {
    "light", "light_blur" -> 1
    "dark", "amoled", "dark_blur" -> 2
    else -> 0
}

data class Options(
    val active: Boolean = false,
    val seconds: Int = 3,
    val theme: Int = 0,
    val regular: Boolean = true,
    val business: Boolean = true,
    val parallel: Int = 3,
    val days: Int = 7,
    val indonesian: Boolean = false,
    val memory: Boolean = false,
    val themeMode: String = "system",
    val systemFont: Boolean = false,
    val cardShape: String = "soft",
    val textScale: Int = 100
)

val Context.options get() = store.data.map {
    val legacyTheme = it[themeChoice] ?: 0
    val mode = it[themeModeKey] ?: legacyThemeMode(legacyTheme)
    val scale = (it[textScaleKey] ?: 100).coerceIn(80, 140)
    val shape = it[cardShapeKey]?.takeIf { s -> s in setOf("square", "soft", "round") } ?: "soft"
    Options(
        it[running] ?: false,
        it[delaySeconds] ?: 3,
        legacyTheme,
        it[regularKey] ?: true,
        it[businessKey] ?: true,
        it[parallelKey] ?: 3,
        it[daysKey] ?: 7,
        it[languageKey] ?: false,
        it[memoryKey] ?: false,
        mode,
        it[systemFontKey] ?: false,
        shape,
        scale
    )
}

suspend fun Context.setActive(value: Boolean) { store.edit { it[running] = value } }
suspend fun Context.setDelay(value: Int) { store.edit { it[delaySeconds] = value } }
suspend fun Context.saveTheme(value: Int) {
    store.edit {
        it[themeChoice] = value
        it[themeModeKey] = legacyThemeMode(value)
    }
}
suspend fun Context.saveThemeMode(mode: String) {
    store.edit {
        it[themeModeKey] = mode
        it[themeChoice] = legacyThemeCode(mode)
    }
}
suspend fun Context.saveSystemFont(system: Boolean) { store.edit { it[systemFontKey] = system } }
suspend fun Context.saveCardShape(shape: String) {
    val normalized = if (shape in setOf("square", "soft", "round")) shape else "soft"
    store.edit { it[cardShapeKey] = normalized }
}
suspend fun Context.saveTextScale(scale: Int) {
    store.edit { it[textScaleKey] = scale.coerceIn(80, 140) }
}

private val regularKey = booleanPreferencesKey("regular")
private val businessKey = booleanPreferencesKey("business")
private val parallelKey = intPreferencesKey("parallel")
private val languageKey = booleanPreferencesKey("indonesian")
private val daysKey = intPreferencesKey("days")

suspend fun Context.applyLimits(o: Options) {
    store.edit {
        it[regularKey] = o.regular
        it[businessKey] = o.business
        it[parallelKey] = o.parallel
        it[daysKey] = o.days
        it[languageKey] = o.indonesian
    }
}

private val memoryKey = booleanPreferencesKey("remember")

suspend fun Context.clearLegacyExclusions() {
    store.edit { it.remove(stringPreferencesKey("excluded_groups")) }
}

suspend fun Context.setMemory(enabled: Boolean) {
    store.edit { it[memoryKey] = enabled }
}

private val accentKey = stringPreferencesKey("accent")
val Context.accentName get() = store.data.map { it[accentKey] }
suspend fun Context.saveAccent(name: String) { store.edit { it[accentKey] = name } }

private val watermarkEnabled = booleanPreferencesKey("watermark.enabled")
private val watermarkText = stringPreferencesKey("watermark.text")
val Context.watermark get() = store.data.map {
    Watermark(it[watermarkEnabled] ?: true, it[watermarkText] ?: DEFAULT_WATERMARK)
}

suspend fun Context.enableWatermark(enabled: Boolean) {
    store.edit { it[watermarkEnabled] = enabled }
}

suspend fun Context.saveWatermark(text: String) {
    store.edit { it[watermarkText] = text.trim().take(160).ifBlank { DEFAULT_WATERMARK } }
}
