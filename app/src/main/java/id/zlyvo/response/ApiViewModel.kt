package id.zlyvo.response

import androidx.compose.runtime.*
import androidx.lifecycle.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ApiViewModel @Inject constructor(private val vault: Vault, private val engine: HttpEngine, val catalog: Catalog, val media: MediaQueue) : ViewModel() {
    val hasKey = vault.configured
    var browsing by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    init { performInitialLoad() }
    private fun performInitialLoad() {
        viewModelScope.launch(Dispatchers.IO) {
            media.clean()
            catalog.ensureLoaded()
        }
    }
    fun refresh() = perform {
        refreshing = true
        try { catalog.refresh() } finally { refreshing = false }
    }
    fun key(value: String) = perform { vault.setKey(value); close() }
    fun chooseEndpoint(e: Endpoint) {
        val current = draft?.profile ?: Profile()
        val next = e.configure(current)
        val cmd = "." + e.path.substringAfterLast('/')
        close()
        draft = Draft(next)
        command = cmd
        sample = (cmd + " " + e.params.values.firstOrNull().orEmpty()).trim()
        selected = 0
        tab = 0
        browsing = false
    }
    var warning by mutableStateOf("")
    val profiles = vault.profiles.catch { warning = "STORAGE" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var draft by mutableStateOf<Draft?>(null)
        private set
    var sample by mutableStateOf("")
    var command by mutableStateOf("")
    var tab by mutableIntStateOf(0)
    var selected by mutableIntStateOf(0)
    var result by mutableStateOf<Fetch?>(null)
        private set
    var fetching by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    private var job: Job? = null

    private fun perform(block: suspend () -> Unit) {
        warning = ""
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { warning = "STORAGE" }
        }
    }

    fun close() {
        cancel()
        result?.binary?.delete()
        result = null
        draft = null
        sample = ""
        command = ""
        warning = ""
    }

    fun open(profile: Profile? = null, test: Boolean = false, duplicate: Boolean = false) {
        close()
        perform {
            val original = profile?.let { requireNotNull(vault.read(it.id)) } ?: Draft()
            draft = if (duplicate) Draft(original.profile.copy(id = UUID.randomUUID().toString(),
                name = original.profile.name + " (2)", enabled = false)) else original
            command = "." + original.profile.endpoint.substringAfterLast('/')
            tab = if (test) 1 else 0
            selected = 0
        }
    }

    fun change(next: Draft) {
        val previous = draft ?: return
        if (previous.copy(profile = previous.profile.copy(actions = next.profile.actions)) != next) {
            cancel()
            result?.binary?.delete()
            result = null
        }
        warning = ""
        draft = next
    }

    fun toggle(p: Profile, enabled: Boolean) = perform {
        val current = requireNotNull(vault.read(p.id))
        vault.save(current.copy(profile = current.profile.copy(enabled = enabled)))
    }
    fun remove(p: Profile) = perform { vault.delete(p.id) }

    private fun input() = Incoming(sample, "Budi")
    fun save() {
        val d = draft ?: return
        if (saving) return
        saving = true
        perform {
            try {
                val sampleInput = input()
                val valid = withContext(Dispatchers.Default) { validate(d.profile, sampleInput, command) }
                if (valid) { vault.save(d); close() } else warning = "INVALID"
            } finally { saving = false }
        }
    }

    fun cancel() {
        job?.cancel()
        fetching = false
    }

    fun fetch() {
        val d = draft ?: return
        cancel()
        warning = ""
        result?.binary?.delete()
        result = null
        fetching = true
        job = viewModelScope.launch {
            try {
                result = engine.fetch(d, Variables(input(), command))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { warning = when (e) { is MissingKey -> "KEY"; is InvalidEndpoint -> "INVALID"; else -> "NETWORK" } }
            finally { if (isActive) fetching = false }
        }
    }
}
