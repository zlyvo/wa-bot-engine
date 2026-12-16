package id.zlyvo.response

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val reply: String,
    val exact: Boolean = false,
    val enabled: Boolean = true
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

@Dao
interface ReplyDao {
    @Query("SELECT * FROM Rule ORDER BY id")
    fun rules(): Flow<List<Rule>>

    @Upsert suspend fun save(rule: Rule)
    @Delete suspend fun delete(rule: Rule)

    @Query("SELECT * FROM History ORDER BY time DESC LIMIT 200")
    fun history(): Flow<List<History>>

    @Query("SELECT MAX(time) FROM History WHERE chat=:chat AND sent=1")
    suspend fun lastSent(chat: String): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM History WHERE fingerprint=:key)")
    suspend fun seen(key: String): Boolean

    @Insert suspend fun record(item: History)

    @Query("DELETE FROM History WHERE time < :before")
    suspend fun prune(before: Long)
}

@Database(entities = [Rule::class, History::class], version = 1, exportSchema = false)
abstract class ReplyDatabase : RoomDatabase() {
    abstract fun dao(): ReplyDao

    companion object {
        private var instance: ReplyDatabase? = null

        @Synchronized fun open(context: Context): ReplyDao {
            val database = instance ?: Room.databaseBuilder(
                context.applicationContext, ReplyDatabase::class.java, "response.db"
            ).build().also { instance = it }
            return database.dao()
        }
    }
}

private val Context.store by preferencesDataStore("settings")
private val running = booleanPreferencesKey("running")
private val delaySeconds = intPreferencesKey("delay")
private val themeChoice = intPreferencesKey("theme")

data class Options(val active: Boolean = false, val seconds: Int = 30, val theme: Int = 0)

val Context.options get() = store.data.map {
    Options(it[running] ?: false, it[delaySeconds] ?: 30, it[themeChoice] ?: 0)
}

suspend fun Context.setActive(value: Boolean) { store.edit { it[running] = value } }
suspend fun Context.setDelay(value: Int) { store.edit { it[delaySeconds] = value } }
suspend fun Context.saveTheme(value: Int) { store.edit { it[themeChoice] = value } }
