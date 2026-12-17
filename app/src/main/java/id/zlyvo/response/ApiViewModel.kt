package id.zlyvo.response

import androidx.compose.runtime.*
import androidx.lifecycle.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class ApiViewModel @Inject constructor(private val vault: Vault, private val engine: HttpEngine, private val db: ReplyDao) : ViewModel() {
    val saved = vault.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AiSettings())
    var draft by mutableStateOf<ChatConfig?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var tested by mutableStateOf<Boolean?>(null)
        private set
    var status by mutableIntStateOf(0)
        private set
    private var job: Job? = null

    var index by mutableIntStateOf(-1)
        private set

    fun start(position: Int = -1) {
        if (busy) return
        index = position
        edit(saved.value.profiles.getOrNull(position) ?: ChatConfig())
    }

    fun setEnabled(position: Int, enabled: Boolean) {
        val current = saved.value
        val list = current.profiles.toMutableList()
        list[position] = list[position].copy(enabled = enabled)
        persist(current.copy(profiles = list))
    }

    fun move(from: Int, to: Int) {
        val list = saved.value.profiles.toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return
        list.add(to, list.removeAt(from))
        persist(saved.value.copy(profiles = list))
    }

    fun instruction(text: String) = persist(saved.value.copy(systemInstruction = text))

    private fun persist(next: AiSettings) {
        if (busy) return
        busy = true
        tested = null
        val before = saved.value
        job = viewModelScope.launch {
            try {
                check(vault.settings.first() == before)
                before.profiles.filter { it.valid }.forEach { db.upgradeLink(it.id) }
                vault.save(next)
                saved.first { it == next }
                draft = null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { tested = false }
            finally { busy = false }
        }
    }

    fun edit(value: ChatConfig?) {
        job?.cancel()
        busy = false
        tested = null
        status = 0
        draft = value
    }

    fun submit(value: ChatConfig?, test: Boolean = false) {
        if (busy) return
        if (!test) {
            val list = saved.value.profiles.toMutableList()
            when {
                value == null -> list.removeAt(index)
                index < 0 -> list.add(value)
                else -> list[index] = value
            }
            persist(saved.value.copy(profiles = list))
            return
        }
        busy = true
        tested = null
        status = 0
        job = viewModelScope.launch {
            try {
                val profile = requireNotNull(value).copy(systemInstruction = saved.value.systemInstruction)
                engine.fetch(profile, "Reply with OK")
                tested = true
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
