package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ApiEditor(vm: ApiViewModel, value: ChatConfig) {
    var remove by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    FullEditor({ vm.edit(null) }, tr("AI connection","Koneksi AI"), { vm.submit(value) }, value.valid && !vm.busy) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Heading(tr("Connection","Koneksi"))
                Pick(tr("Provider","Penyedia"), value.provider.label, Provider.entries.map { it.label }) {
                    val provider = Provider.entries[it]
                    if (provider != value.provider) vm.edit(when (provider) {
                        Provider.OPENAI -> ChatConfig()
                        Provider.GEMINI -> ChatConfig(provider = provider, endpoint = "", model = "gemini-2.5-flash")
                        Provider.CLOUDFLARE -> ChatConfig(provider = provider, endpoint = "", model = "@cf/meta/llama-3.1-8b-instruct")
                    }.copy(enabled = value.enabled))
                }
                if (value.provider == Provider.CLOUDFLARE) {
                    Field("Account ID", value.account) { vm.edit(value.copy(account = it.trim(), apiKey = "")) }
                    Hint(tr("Use the 32-character account ID and a Workers AI API token.",
                        "Gunakan ID akun 32 karakter dan token API Workers AI."))
                }
                if (value.provider == Provider.OPENAI) {
                Field("Endpoint", value.endpoint) {
                    val next = value.copy(endpoint = it.trim())
                    val keep = runCatching { next.id == value.id }.getOrDefault(false)
                    vm.edit(if (keep) next else next.copy(apiKey = ""))
                }
                Hint(tr("HTTPS · /v1/chat/completions or /v1/responses. Changing the endpoint clears the key.",
                    "HTTPS · /v1/chat/completions atau /v1/responses. Ganti endpoint akan mengosongkan kunci."))
                }
                Field("API key", value.apiKey, secret = true) { vm.edit(value.copy(apiKey = it.trim())) }
            }
            Panel {
                Heading(tr("Response preferences","Preferensi balasan"))
                Field("Model", value.model) { vm.edit(value.copy(model = it.trim())) }
                if (value.provider == Provider.OPENAI) Pick("Effort", value.effort, efforts) { vm.edit(value.copy(effort = efforts[it])) }
                Hint(tr("All AI rules can use this API, including chat history when memory is on.",
                    "Semua aturan AI dapat memakai API ini beserta riwayat chat jika memori aktif."))
            }
            Panel {
                Hint(tr("Test sends “Reply with OK” and may incur charges.",
                    "Tes mengirim “Reply with OK” dan bisa dikenai biaya."))
                Button({ testing = true; vm.submit(value, test = true) }, Modifier.fillMaxWidth().heightIn(min=48.dp), enabled = value.valid && !vm.busy) {
                    Text(tr("Test connection","Uji koneksi"))
                }
                if (!testing && vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!testing && vm.tested == false) Text(tr("Failed. Check settings and connection.","Gagal. Periksa setelan dan koneksi.") +
                    (if (vm.status > 0) " HTTP " + vm.status else ""), color = MaterialTheme.colorScheme.error)
                if (vm.index >= 0) TextButton({ remove = true }, enabled = !vm.busy) {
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
