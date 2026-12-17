package id.zlyvo.response

import androidx.compose.runtime.*
import androidx.lifecycle.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class ApiViewModel @Inject constructor(private val vault: Vault, private val engine: HttpEngine) : ViewModel() {
    val saved = vault.chat.catch { emit(null) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    var draft by mutableStateOf<ChatConfig?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var tested by mutableStateOf<Boolean?>(null)
        private set
    var status by mutableIntStateOf(0)
        private set
    private var job: Job? = null

    fun edit(value: ChatConfig?) {
        job?.cancel()
        busy = false
        tested = null
        status = 0
        draft = value
    }

    fun submit(value: ChatConfig?, test: Boolean = false) {
        if (busy) return
        busy = true
        tested = null
        status = 0
        job = viewModelScope.launch {
            try {
                if (test) {
                    engine.fetch(requireNotNull(value), "Reply with OK")
                    tested = true
                } else {
                    vault.save(value)
                    draft = null
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                tested = false
                status = (e as? ApiFailure)?.status ?: 0
            } finally {
                if (isActive) busy = false
            }
        }
    }
}
