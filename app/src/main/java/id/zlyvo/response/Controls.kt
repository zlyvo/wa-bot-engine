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
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.background,
            unfocusedContainerColor = MaterialTheme.colorScheme.background,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
        singleLine = !multi, minLines = if (multi) 2 else 1, maxLines = if (multi) 8 else 1,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
fun Toggle(label: String, checked: Boolean, subtitle: String? = null, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = set,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onTertiary,
                checkedTrackColor = MaterialTheme.colorScheme.tertiary,
                checkedBorderColor = MaterialTheme.colorScheme.tertiary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.background,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
    }
}

@Composable
fun Pick(label: String, value: String, choices: List<String>, set: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton(
            { open = true },
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground
            )
        ) {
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
fun Trigger.title() = tr(listOf("Exact","Starts with","Ends with","Contains","Regex","All messages")[ordinal], label)

@Composable
fun RuleEditor(rule: Rule, profiles: Map<String,String>, dismiss: () -> Unit, save: (Rule) -> Unit) {
    var r by remember(rule) { mutableStateOf(if (rule.api in profiles) rule.copy(api = "AI") else rule) }
    var audience by remember(rule) { mutableStateOf(rule.audience) }
    fun hasEntries(raw: String) = raw.split(',', '\n').any { it.isNotBlank() }
    val audienceOk = when (audience) {
        Audience.EXCEPT -> hasEntries(r.deny)
        Audience.ONLY -> hasEntries(r.allow)
        else -> true
    }
    val regexOk = r.mode != Trigger.REGEX || runCatching { com.google.re2j.Pattern.compile(r.keyword) }.isSuccess
    val valid = audienceOk && regexOk && (r.keyword.isNotBlank() || r.mode == Trigger.ALL_MESSAGES) &&
        (r.personal || r.groups) && (if (r.api.isBlank()) r.reply.isNotBlank() else r.api in profiles)
    FullEditor(dismiss, tr("Rule","Aturan"), {
        save(r.copy(approvedFor = r.api, savedContacts = audience == Audience.CONTACTS,
            allow = if (audience == Audience.ONLY) r.allow else "",
            deny = if (audience == Audience.EXCEPT || audience == Audience.ONLY && rule.allow.isNotBlank() && rule.deny.isNotBlank()) r.deny else "",
            keyword = if (r.mode == Trigger.ALL_MESSAGES) "*" else r.keyword.trim()))
    }, valid) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Field(tr("Rule name","Nama aturan"),r.name) { r=r.copy(name=it) }
                Pick(tr("Trigger","Pemicu"),r.mode.title(), Trigger.entries.map { it.title() }) {
                    r=r.copy(trigger=Trigger.entries[it].name)
                }
                if (r.mode != Trigger.ALL_MESSAGES)
                    Field(tr("Command or pattern","Perintah atau pola"),r.keyword) { r=r.copy(keyword=it) }
                else Text(tr("Matches every allowed message","Semua pesan yang diizinkan akan diproses"), color=MaterialTheme.colorScheme.error)
                if (!regexOk) Text(tr("Invalid RE2 pattern","Pola RE2 tidak valid"))
                Toggle(tr("Case sensitive","Peka huruf besar"),r.sensitive) { r=r.copy(sensitive=it) }
                val choices = mapOf("" to tr("Local","Lokal"), "AI" to "AI")
                Pick(tr("Reply","Balasan"),choices[r.api] ?: tr("Relink required","Hubungkan ulang"),choices.values.toList()) {
                    r=r.copy(api=choices.keys.elementAt(it))
                }
                if (r.api.isEmpty()) Field(tr("Reply text","Teks balasan"),r.reply,true) { r=r.copy(reply=it) }
                else if (profiles.isEmpty()) Hint(tr("Add an API first.", "Tambahkan API dahulu."))
                else Hint(tr("Matching messages and enabled memory may be sent to each API in priority order.",
                    "Pesan yang cocok dan memori aktif dapat dikirim ke tiap API sesuai urutan."))
            }
            Panel {
                Heading(tr("Audience","Penerima"))
                Toggle(tr("Private chats","Chat pribadi"),r.personal) { r=r.copy(personal=it) }
                Toggle(tr("Groups","Grup"),r.groups) { r=r.copy(groups=it) }
                AudiencePicker(audience) { audience = it }
                if (audience == Audience.ONLY)
                    ContactSelection(r.allow, excluded = false) { r = r.copy(allow = it) }
                if (audience == Audience.EXCEPT || audience == Audience.ONLY && rule.allow.isNotBlank() && rule.deny.isNotBlank())
                    ContactSelection(r.deny, excluded = true) { r = r.copy(deny = it) }
                Field(tr("Priority","Prioritas"),r.priority.toString()) { r=r.copy(priority=it.toIntOrNull() ?: 0) }
                Field(tr("Cooldown (seconds, 0 = default)","Jeda (detik, 0 = bawaan)"),r.cooldown.toString()) {
                    r=r.copy(cooldown=(it.toIntOrNull() ?: 0).coerceIn(0,86400))
                }
            }
        }
    }
}
