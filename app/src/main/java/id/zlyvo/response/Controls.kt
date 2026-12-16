package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp

@Composable
fun Field(label: String, value: String, multi: Boolean = false, secret: Boolean = false, set: (String) -> Unit) {
    OutlinedTextField(value, set, Modifier.fillMaxWidth(), label = { Text(label) },
        singleLine = !multi, minLines = if (multi) 2 else 1, maxLines = if (multi) 8 else 1,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
fun Toggle(label: String, checked: Boolean, set: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, set)
    }
}

@Composable
fun Pick(label: String, value: String, choices: List<String>, set: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }, Modifier.fillMaxWidth()) {
            Text("$label · $value  ▾", Modifier.weight(1f))
        }
        DropdownMenu(open, { open = false }) {
            choices.forEachIndexed { index, name ->
                DropdownMenuItem({ Text(name) }, { open = false; set(index) })
            }
        }
    }
}

@Composable
fun RuleEditor(rule: Rule, profiles: Map<String, String>, dismiss: () -> Unit, save: (Rule) -> Unit) {
    var r by remember(rule) { mutableStateOf(rule) }
    var consent by remember(r.api, r.mode) { mutableStateOf(false) }
    val regexOk = r.mode != Trigger.REGEX || runCatching { com.google.re2j.Pattern.compile(r.keyword) }.isSuccess
    val valid = regexOk && (r.api.isBlank() || consent) && (r.keyword.isNotBlank() || r.mode == Trigger.ALL_MESSAGES) &&
        (r.personal || r.groups) && (if (r.api.isBlank()) r.reply.isNotBlank() else r.api in profiles)
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (r.id == 0L) "Aturan baru" else "Edit aturan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Nama aturan", r.name) { r = r.copy(name = it) }
                Pick("Pemicu", r.mode.label, Trigger.entries.map { it.label }) {
                    r = r.copy(trigger = Trigger.entries[it].name)
                }
                if (r.mode == Trigger.ALL_MESSAGES) Text("Semua pesan yang lolos filter akan diproses.", color = MaterialTheme.colorScheme.error)
                else Field("Pola atau perintah", r.keyword) { r = r.copy(keyword = it) }
                if (!regexOk) Text("Regex RE2 tidak valid")
                Toggle("Peka huruf besar", r.sensitive) { r = r.copy(sensitive = it) }
                val choices = mapOf("" to "Teks lokal") + profiles
                Pick("Balasan", choices[r.api] ?: "Profil hilang", choices.values.toList()) {
                    r = r.copy(api = choices.keys.elementAt(it))
                }
                if (r.api.isBlank()) Field("Balasan", r.reply, true) { r = r.copy(reply = it) }
                else Toggle("Saya menyetujui pengiriman data pesan sesuai template ke API ini.", consent) { consent = it }
                Toggle("Pribadi", r.personal) { r = r.copy(personal = it) }
                Toggle("Grup", r.groups) { r = r.copy(groups = it) }
                Field("Izinkan nama / nomor, pisah koma", r.allow) { r = r.copy(allow = it) }
                Field("Blokir nama / nomor, pisah koma", r.deny) { r = r.copy(deny = it) }
                Text("Nama bisa sama. Nomor hanya tersedia pada sebagian notifikasi.")
                Field("Prioritas (tertinggi dulu)", r.priority.toString()) {
                    r = r.copy(priority = it.toIntOrNull() ?: 0)
                }
                Field("Jeda detik (0 = bawaan)", r.cooldown.toString()) {
                    r = r.copy(cooldown = (it.toIntOrNull() ?: 0).coerceIn(0,86400))
                }
            }
        }, confirmButton = {
            TextButton({ save(r.copy(keyword = if (r.mode == Trigger.ALL_MESSAGES) "*" else r.keyword.trim())) },
                enabled = valid) { Text("Simpan") }
        }, dismissButton = { TextButton(dismiss) { Text("Batal") } })
}
