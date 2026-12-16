package id.zlyvo.response

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.launch

@HiltAndroidApp
class BotApp : Application()

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides @Singleton fun database(app: Application): ReplyDao = ReplyDatabase.open(app)
}

@HiltViewModel
class BotViewModel @Inject constructor(val db: ReplyDao, val backup: Backup, private val app: Application) : ViewModel() {
    val rules = db.rules()
    val history = db.history()
    val events = db.events()
    val counts = db.counts()
    val settings = app.options
    fun activate(value: Boolean) { viewModelScope.launch { app.setActive(value) } }
    fun save(rule: Rule) { viewModelScope.launch { db.save(rule) } }
    fun delete(rule: Rule) { viewModelScope.launch { db.delete(rule) } }
}
