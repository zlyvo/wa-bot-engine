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
    FullEditor({ vm.edit(null) }, "AI", { vm.submit(value) }, value.valid && !vm.busy) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Field("Endpoint", value.endpoint) {
                    val next = value.copy(endpoint = it.trim())
                    val keep = runCatching { next.id == value.id }.getOrDefault(false)
                    vm.edit(if (keep) next else next.copy(apiKey = ""))
                }
                Hint(tr("HTTPS · /v1/chat/completions or /v1/responses. Changing the endpoint clears the key.",
                    "HTTPS · /v1/chat/completions atau /v1/responses. Ganti endpoint akan mengosongkan kunci."))
                Field("API key", value.apiKey, secret = true) { vm.edit(value.copy(apiKey = it.trim())) }
                Field("Model", value.model) { vm.edit(value.copy(model = it.trim())) }
                Pick("Effort", value.effort, efforts) { vm.edit(value.copy(effort = efforts[it])) }
                Field(tr("System instruction (optional)", "Instruksi sistem (opsional)"),
                    value.systemInstruction, multi = true) { vm.edit(value.copy(systemInstruction = it)) }
                Hint(tr("Applies to every AI request, including tests. Example: Reply briefly in English. Excluded from exports.",
                    "Berlaku untuk semua permintaan AI, termasuk tes. Contoh: Jawab singkat dalam bahasa Indonesia. Tidak ikut diekspor."))
                Hint(tr("Auto uses the model default. Test sends “Reply with OK” and may incur charges.",
                    "Auto memakai bawaan model. Tes mengirim “Reply with OK” dan bisa dikenai biaya."))
                OutlinedButton({ vm.submit(value, test = true) }, enabled = value.valid && !vm.busy) {
                    Text(tr("Test connection","Uji koneksi"))
                }
                if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (vm.tested == true) Text(tr("Text response received","Balasan teks diterima"))
                if (vm.tested == false) Text(tr("Failed. Check settings and connection.","Gagal. Periksa setelan dan koneksi.") +
                    (if (vm.status > 0) " HTTP " + vm.status else ""), color = MaterialTheme.colorScheme.error)
                if (saved != null) TextButton({ remove = true }, enabled = !vm.busy) {
                    Text(tr("Remove connection","Hapus koneksi"), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (remove) Confirm(tr("Delete the connection and key?", "Hapus koneksi dan kunci?"), { remove = false }) {
        remove = false
        vm.submit(null)
    }
}
