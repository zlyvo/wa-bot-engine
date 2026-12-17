package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ApiEditor(vm: ApiViewModel, value: ChatConfig) {
    val saved by vm.saved.collectAsState()
    var remove by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    FullEditor({ vm.edit(null) }, tr("AI connection","Koneksi AI"), { vm.submit(value) }, value.valid && !vm.busy) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Heading(tr("Connection","Koneksi"))
                Field("Endpoint", value.endpoint) {
                    val next = value.copy(endpoint = it.trim())
                    val keep = runCatching { next.id == value.id }.getOrDefault(false)
                    vm.edit(if (keep) next else next.copy(apiKey = ""))
                }
                Hint(tr("HTTPS · /v1/chat/completions or /v1/responses. Changing the endpoint clears the key.",
                    "HTTPS · /v1/chat/completions atau /v1/responses. Ganti endpoint akan mengosongkan kunci."))
                Field("API key", value.apiKey, secret = true) { vm.edit(value.copy(apiKey = it.trim())) }
            }
            Panel {
                Heading(tr("Response preferences","Preferensi balasan"))
                Field("Model", value.model) { vm.edit(value.copy(model = it.trim())) }
                Pick("Effort", value.effort, efforts) { vm.edit(value.copy(effort = efforts[it])) }
                Field(tr("System instruction (optional)", "Instruksi sistem (opsional)"),
                    value.systemInstruction, multi = true) { vm.edit(value.copy(systemInstruction = it)) }
                Hint(tr("Applies to every AI request, including tests. Example: Reply briefly in English. Excluded from exports.",
                    "Berlaku untuk semua permintaan AI, termasuk tes. Contoh: Jawab singkat dalam bahasa Indonesia. Tidak ikut diekspor."))
            }
            Panel {
                Hint(tr("Auto uses the model default. Test sends “Reply with OK” and may incur charges.",
                    "Auto memakai bawaan model. Tes mengirim “Reply with OK” dan bisa dikenai biaya."))
                Button({ testing = true; vm.submit(value, test = true) }, Modifier.fillMaxWidth().heightIn(min=48.dp), enabled = value.valid && !vm.busy) {
                    Text(tr("Test connection","Uji koneksi"))
                }
                if (!testing && vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!testing && vm.tested == false) Text(tr("Failed. Check settings and connection.","Gagal. Periksa setelan dan koneksi.") +
                    (if (vm.status > 0) " HTTP " + vm.status else ""), color = MaterialTheme.colorScheme.error)
                if (saved != null) TextButton({ remove = true }, enabled = !vm.busy) {
                    Text(tr("Remove connection","Hapus koneksi"), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (testing) {
        val close = { testing = false; vm.edit(value) }
        when (vm.tested) {
            null -> FeedbackSheet(Feedback.SENDING,tr("Testing connection","Menguji koneksi"),
                tr("Waiting for a text response…","Menunggu balasan teks…"), close)
            true -> FeedbackSheet(Feedback.SUCCESS,tr("Connection successful","Koneksi berhasil"),
                tr("Your model returned text. Save to use these settings.","Model mengirim teks. Simpan untuk memakai setelan ini."),
                close,tr("Save","Simpan"), { testing = false; vm.submit(value) })
            false -> FeedbackSheet(Feedback.ERROR,tr("Connection failed","Koneksi gagal"),
                (if (vm.status > 0) "HTTP " + vm.status + " · " else "") +
                    tr("Check your endpoint, model and API key.","Periksa endpoint, model dan kunci API."),
                close,tr("Try again","Coba lagi"), { vm.submit(value, test = true) })
        }
    }
    if (remove) Confirm(tr("Delete the connection and key?", "Hapus koneksi dan kunci?"), { remove = false }) {
        remove = false
        vm.submit(null)
    }
}
