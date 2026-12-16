package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

fun LazyListScope.apiList(profiles: List<Profile>, vm: ApiViewModel, rules: List<Rule>, addRule: (Rule) -> Unit) {
    item {
        Button({ vm.open() }, Modifier.fillMaxWidth()) { Text("+  Profil API baru") }
        if (vm.warning.isNotEmpty()) Text(vm.warning, color = MaterialTheme.colorScheme.error)
    }
    if (profiles.isEmpty()) item {
        Panel {
            Text("Hubungkan layanan REST", style = MaterialTheme.typography.titleLarge)
            Text("Siapkan permintaan HTTPS, uji dengan pesan contoh, lalu ketuk field JSON untuk memilih balasan.")
            Text("Pesan diteruskan sesuai template saat aturan aktif cocok. Gunakan hanya layanan tepercaya.")
        }
    }
    items(profiles, key = { it.id }) { p ->
        var confirm by remember { mutableStateOf(false) }
        Panel {
            Toggle(p.name, p.enabled) { vm.toggle(p, it) }
            Text("${p.method}   ·   TEKS   ·   ${p.actions.size} tindakan", color = MaterialTheme.colorScheme.primary)
            Text(p.prettyHost, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.description.isNotBlank()) Text(p.description)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton({ vm.open(p) }) { Text("Edit") }
                TextButton({ vm.open(p, test = true) }) { Text("Uji API") }
                TextButton({ vm.open(p, duplicate = true) }) { Text("Salin") }
                TextButton({ confirm = true }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            }
            OutlinedButton({ addRule(Rule(keyword = "", reply = "", api = p.id, trigger = Trigger.STARTS_WITH.name)) }) {
                Text("+ Hubungkan perintah")
            }
        }
        if (confirm) {
            val linked = rules.any { it.api == p.id }
            AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Hapus ${p.name}?") },
                text = { Text(if (linked) "Lepaskan tautan pada aturan terkait dulu." else "Kredensial profil juga dihapus.") },
                confirmButton = { TextButton({ vm.remove(p); confirm = false }, enabled = !linked) { Text("Hapus") } },
                dismissButton = { TextButton({ confirm = false }) { Text("Tutup") } })
        }
    }
}

@Composable
fun ApiEditor(vm: ApiViewModel, d: Draft) {
    val p = d.profile
    Dialog({ if (!vm.saving) vm.close() }, properties = DialogProperties(usePlatformDefaultWidth = false,
        securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(vm::close, enabled = !vm.saving) { Text("Tutup") }
                    Text(p.name.ifBlank { "Profil baru" }, Modifier.weight(1f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    Button(vm::save, enabled = !vm.saving && !vm.fetching) { Text("Simpan") }
                }
                TabRow(selectedTabIndex = vm.tab) {
                    listOf("Permintaan", "Uji API", "Balasan").forEachIndexed { i, name ->
                        Tab(vm.tab == i, { vm.tab = i }, text = { Text(name) })
                    }
                }
                if (vm.warning.isNotBlank()) Text(vm.warning, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
                key(vm.tab) {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (vm.tab) {
                            0 -> item { RequestFields(d, vm::change) }
                            1 -> tester(vm, d)
                            else -> actions(vm, d)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestFields(d: Draft, change: (Draft) -> Unit) {
    val p = d.profile
    fun update(next: Profile) = change(d.copy(profile = next))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Layanan", style = MaterialTheme.typography.titleLarge)
        Field("Nama API", p.name) { update(p.copy(name = it)) }
        Field("Deskripsi", p.description) { update(p.copy(description = it)) }
        Toggle("Profil aktif", p.enabled) { update(p.copy(enabled = it)) }
        Field("Base URL HTTPS", p.base) {
            change(Draft(p.copy(base = it), if (it.substringAfter("://").substringBefore('/') ==
                p.base.substringAfter("://").substringBefore('/')) d.secret else ""))
        }
        Field("Endpoint · /api/chat", p.endpoint) { update(p.copy(endpoint = it)) }
        Pick("Metode", p.method, methods) { update(p.copy(method = methods[it])) }
        Field("Timeout detik · 1–120", p.timeout.toString()) {
            update(p.copy(timeout = it.toIntOrNull() ?: 0))
        }
        HorizontalDivider()
        Text("Autentikasi", style = MaterialTheme.typography.titleLarge)
        Pick("Jenis", p.auth.name, Auth.entries.map { it.name }) {
            change(Draft(p.copy(auth = Auth.entries[it])))
        }
        if (p.auth == Auth.HEADER || p.auth == Auth.QUERY)
            Field("Nama API key", p.keyName) { update(p.copy(keyName = it)) }
        if (p.auth != Auth.NONE) {
            val hint = when (p.auth) {
                Auth.BASIC -> "pengguna:kata_sandi"
                Auth.CUSTOM -> "Header=nilai per baris"
                else -> "Token atau kunci"
            }
            Field(hint, d.secret, p.auth == Auth.CUSTOM, secret = true) { change(d.copy(secret = it)) }
            Text("Dienkripsi di perangkat. Mengganti host menghapus kredensial dari isian ini.")
        }
        HorizontalDivider()
        Text("Parameter", style = MaterialTheme.typography.titleLarge)
        Text("Satu nama=nilai per baris. Masukkan kunci rahasia melalui autentikasi. Contoh q={{args}}")
        Field("Header", p.headers, true, secret = true) { update(p.copy(headers = it)) }
        Field("Query", p.query, true) { update(p.copy(query = it)) }
        Field("Path · id={{args.0}} untuk /{id}", p.paths, true) { update(p.copy(paths = it)) }
        if (p.method != "GET") {
            Pick("Body", p.format.name, Body.entries.map { it.name }) { update(p.copy(format = Body.entries[it])) }
            if (p.format == Body.JSON) Text("""Contoh {"prompt":"{{args}}"}""")
            Field("Isi permintaan", p.body, true) { update(p.copy(body = it)) }
        }
        Text("Variabel · {{message}}  {{args}}  {{args.0}}  {{sender}}  {{group}}  {{phone}}  {{command}}  {{timestamp}}  {{package}}")
        Field("Teks saat API gagal (opsional)", p.error, true) { update(p.copy(error = it)) }
    }
}

private fun LazyListScope.tester(vm: ApiViewModel, d: Draft) {
    val p = d.profile
    item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${p.method} · ${p.prettyHost}", fontWeight = FontWeight.Bold)
            Field("Contoh perintah · .ai", vm.command) { vm.command = it }
            Field("Pesan contoh · .ai Halo", vm.sample, true) { vm.sample = it }
            Text("Fetch mengirim permintaan sungguhan, termasuk autentikasi. Metode tulis dapat mengubah data layanan. Tidak ada pesan WhatsApp yang dikirim.")
            if (vm.fetching) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                OutlinedButton(vm::cancel) { Text("Batalkan") }
            } else Button(vm::fetch, Modifier.fillMaxWidth()) { Text("Fetch API") }
        }
    }
    val f = vm.result ?: return
    item {
        Text("HTTP ${f.code}   ·   ${f.ms} ms   ·   ${f.size} byte",
            color = if (f.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Text(f.mime)
        if (!f.ok) Text("Permintaan gagal. Periksa respons dan konfigurasi.", color = MaterialTheme.colorScheme.error)
        Expand("Header respons", f.headers)
        Expand("Respons mentah", f.raw)
    }
    if (f.tree == null) item {
        OutlinedButton({ vm.choose(Source.PLAIN_TEXT, "$") }) { Text("Gunakan teks mentah") }
    } else {
        item {
            val json by produceState("", f) {
                value = withContext(Dispatchers.Default) {
                    Json { prettyPrint = true }.encodeToString(JsonElement.serializer(), f.tree)
                }
            }
            Expand("Format JSON", json)
            Text("Pilih field untuk balasan ${vm.selected + 1}", style = MaterialTheme.typography.titleMedium)
            Text("Ketuk tanda + untuk membuka cabang, lalu pilih nilainya.")
        }
        item { key(f) { JsonNode("$", "$", f.tree) { vm.choose(Source.JSON_PATH, it) } } }
    }
}

@Composable
private fun Expand(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = !open }) { Text((if (open) "− " else "+ ") + title) }
    if (open) {
        var limit by remember(text) { mutableIntStateOf(4096) }
        SelectionContainer { Text(text.take(limit), style = MaterialTheme.typography.bodySmall) }
        if (text.length > limit) TextButton({ limit += 4096 }) { Text("Lihat lagi") }
    }
}

@Composable
private fun JsonNode(label: String, path: String, node: JsonElement, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(path == "$") }
    var limit by remember { mutableIntStateOf(25) }
    val size = when (node) {
        is JsonObject -> node.size
        is JsonArray -> node.size
        else -> -1
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (size >= 0) IconButton({ open = !open }) { Text(if (open) "−" else "+") }
        Text(if (size >= 0) "$label  ($size)" else "$label · ${node.jsonPrimitive.content.take(120)}",
            Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        TextButton({ choose(path) }, enabled = node != JsonNull) { Text("Pilih") }
    }
    if (open && size >= 0) Column(Modifier.padding(start = if (path.length < 45) 10.dp else 0.dp)) {
        when (node) {
            is JsonObject -> node.entries.take(limit).forEach { (k,v) -> JsonNode(k, Paths.child(path,k), v, choose) }
            is JsonArray -> node.take(limit).forEachIndexed { i,v -> JsonNode("[$i]", "$path[$i]", v, choose) }
            else -> Unit
        }
        if (size > limit) TextButton({ limit += 25 }) { Text("Buka 25 lagi") }
    }
}

private fun ApiViewModel.choose(source: Source, value: String) {
    val d = draft ?: return
    val updated = d.profile.actions.toMutableList()
    updated[selected] = updated[selected].copy(source = source, value = value, before = false)
    change(d.copy(profile = d.profile.copy(actions = updated)))
    tab = 2
}

private fun LazyListScope.actions(vm: ApiViewModel, d: Draft) {
    val p = d.profile
    val list = p.actions
    fun replace(next: List<Action>) {
        vm.selected = vm.selected.coerceAtMost(next.lastIndex)
        vm.change(d.copy(profile = p.copy(actions = next)))
    }
    item {
        Text("Urutan balasan teks", style = MaterialTheme.typography.titleLarge)
        Text("Pesan awal dijalankan lebih dulu. Setelah API berhasil, pesan lainnya dikirim sesuai urutan.")
    }
    itemsIndexed(list) { i, action ->
        fun change(a: Action) = replace(list.toMutableList().apply { set(i, a) })
        fun move(to: Int) = replace(list.toMutableList().apply { add(to, removeAt(i)) })
        Panel {
            Text("Balasan ${i+1}", fontWeight = FontWeight.Bold)
            Pick("Sumber", action.source.name, Source.entries.map { it.name }) { idx ->
                val type = Source.entries[idx]
                change(action.copy(source = type, before = false, value =
                    if (type == Source.JSON_PATH || type == Source.PLAIN_TEXT) "$" else ""))
            }
            if (action.source != Source.PLAIN_TEXT)
                Field(if (action.source == Source.JSON_PATH) "JSON Path" else "Teks balasan", action.value, true) {
                    change(action.copy(value = it))
                }
            if (action.source == Source.JSON_PATH) OutlinedButton({ vm.selected = i; vm.tab = 1 }) { Text("Pilih dari hasil Fetch") }
            if (action.source == Source.TEMPLATE) Text("Contoh · Halo {{sender}}, {{response.data.answer}}")
            if (action.source == Source.TEMPLATE || action.source == Source.STATIC_TEXT)
                Toggle("Sebelum API", action.before) { change(action.copy(before = it)) }
            Field("Tunda 0–60000 ms", action.delayMs.toString()) {
                change(action.copy(delayMs = it.toLongOrNull() ?: 0))
            }
            Toggle("Lanjut jika gagal", action.continueOnError) { change(action.copy(continueOnError = it)) }
            Row {
                TextButton({ move(i - 1) }, enabled = i > 0) { Text("Naik") }
                TextButton({ move(i + 1) }, enabled = i < list.lastIndex) { Text("Turun") }
                TextButton({ replace(list.filterIndexed { j,_ -> i != j }) }, enabled = list.size > 1) { Text("Hapus") }
            }
        }
    }
    item {
        OutlinedButton({ replace(list + Action()); vm.selected = list.size }, enabled = list.size < 10) {
            Text("+ Tambah balasan")
        }
    }
}
