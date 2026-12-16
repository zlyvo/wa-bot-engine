package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

@Composable fun ErrorBanner(code: String) {
    Text(when(code) {
        "KEY" -> tr("Add an API key in Settings.","Tambahkan kunci API di Setelan.")
        "INVALID" -> tr("Select an endpoint and check parameters and responses.","Pilih endpoint dan periksa parameter serta balasan.")
        "NETWORK" -> tr("Request failed. Check the connection, size and parameters.","Permintaan gagal. Periksa koneksi, ukuran dan parameter.")
        else -> tr("Unable to load or save data.","Data gagal dimuat atau disimpan.")
    },color=MaterialTheme.colorScheme.error)
}

fun LazyListScope.apiList(profiles: List<Profile>, vm: ApiViewModel, rules: List<Rule>,
                          ready: Boolean, settings: () -> Unit, add: (Rule) -> Unit) {
    item { Button({ vm.browsing=true },Modifier.fillMaxWidth()) { Text(tr("Browse endpoints","Jelajahi endpoint")) } }
    if (!ready) item { OutlinedButton(settings) { Text(tr("Set up API key","Pasang kunci API")) } }
    if (vm.warning.isNotEmpty()) item { ErrorBanner(vm.warning) }
    if (profiles.isEmpty()) item { Panel {
        Heading(tr("Start with an endpoint","Mulai dengan endpoint"))
        Hint(tr("Pick a service, test a sample, then choose a field for your reply.",
            "Pilih layanan, uji pesan contoh, lalu pilih field balasan."))
    } }
    items(profiles,key={ it.id }) { p ->
        var confirm by remember { mutableStateOf(false) }
        Panel {
            Toggle(p.name,p.enabled) { vm.toggle(p,it) }
            Hint(if (p.catalogBound) p.endpoint + " · " + p.actions.joinToString { it.kind.name }
                else tr("Select a new endpoint to reactivate","Pilih endpoint baru untuk mengaktifkan kembali"))
            if (p.description.isNotBlank()) Text(p.description)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton({ vm.open(p) }) { Text(tr("Edit","Ubah")) }
                TextButton({ vm.open(p,test=true) }) { Text(tr("Test","Uji")) }
                TextButton({ vm.open(p,duplicate=true) }) { Text(tr("Copy","Salin")) }
                TextButton({ confirm=true }) { Text(tr("Delete","Hapus"),color=MaterialTheme.colorScheme.error) }
            }
            val linked = rules.filter { it.api == p.id }
            linked.forEach { rule ->
                OutlinedButton({ add(rule) },Modifier.fillMaxWidth()) {
                    Text(tr("Edit rule","Ubah aturan") + " · " + rule.name.ifBlank { rule.keyword })
                }
            }
            OutlinedButton({ add(Rule(keyword="."+p.endpoint.substringAfterLast('/'),reply="",api=p.id,trigger="STARTS_WITH")) },
                enabled=p.catalogBound) { Text(if (linked.isEmpty()) tr("Link command","Hubungkan perintah") else tr("Add another command","Tambah perintah lain")) }
        }
        if (confirm) {
            if (rules.any { it.api==p.id }) AlertDialog(onDismissRequest={ confirm=false },
                text={ Text(tr("Unlink this profile in Rules first.","Lepaskan profil dari aturan dulu.")) },
                confirmButton={ TextButton({confirm=false}) {Text("OK")} })
            else Confirm(tr("Delete this profile?","Hapus profil ini?"),{confirm=false}) { vm.remove(p); confirm=false }
        }
    }
}

@Composable fun CatalogScreen(vm: ApiViewModel) {
    val entries by vm.catalog.entries.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    val categories = listOf("") + entries.map { it.category }.distinct().sorted()
    val matches = remember(entries,query,category) {
        entries.filter { (category.isBlank() || category==it.category) && "${it.title} ${it.category} ${it.path}".contains(query,true) }
    }
    FullEditor({ vm.browsing=false },tr("Endpoints","Daftar endpoint"),null) {
        Column(Modifier.padding(horizontal=16.dp)) {
            Field(tr("Search endpoints","Cari endpoint"),query) { query=it }
        }
        key(query,category) {
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(query.isBlank()) item {
                    val all=tr("All","Semua")
                    Pick(tr("Category","Kategori"),category.ifBlank { all },categories.map { it.ifBlank { all } }) { category=categories[it] }
                    TextButton(vm::refresh,enabled=!vm.refreshing) { Text(tr("Refresh","Perbarui")+" · ${matches.size}") }
                    if(vm.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(vm.warning.isNotEmpty()) ErrorBanner(vm.warning)
                }
                if(matches.isEmpty()) item { Hint(tr("No matching endpoints","Endpoint tidak ditemukan")) }
                items(matches) { e ->
                    Surface(onClick={ vm.chooseEndpoint(e) },shape=MaterialTheme.shapes.large,
                        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Hint(e.category + if(e.premium) "   ·   Premium" else "")
                            Heading(e.title)
                            Hint(e.path+"   "+e.params.keys.joinToString())
                        }
                    }
                }
            }
        }
    }
}

@Composable fun ApiEditor(vm: ApiViewModel,d: Draft) {
    val p=d.profile
    fun update(next: Profile) = vm.change(Draft(next))
    FullEditor({if (!vm.saving) vm.close()},p.name,vm::save,!vm.saving && !vm.fetching) {
        TabRow(vm.tab) {
            listOf(tr("Setup","Profil"),tr("Test","Uji"),tr("Replies","Balasan")).forEachIndexed { i,title ->
                Tab(vm.tab==i,{vm.tab=i},text={Text(title)})
            }
        }
        if (vm.warning.isNotBlank()) ErrorBanner(vm.warning)
        key(vm.tab) {
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                when(vm.tab) {
                    0 -> {
                        item { Panel {
                            Field(tr("API name","Nama API"),p.name) { update(p.copy(name=it)) }
                            Field(tr("Description","Deskripsi"),p.description,true) { update(p.copy(description=it)) }
                            Toggle(tr("Active","Aktif"),p.enabled) { update(p.copy(enabled=it)) }
                            OutlinedButton({vm.browsing=true}) { Text(if(p.catalogBound) p.endpoint else tr("Select endpoint","Pilih endpoint")) }
                        } }
                        item { Panel {
                            Heading(tr("Parameters","Parameter"))
                            Hint(tr("One name=value per line. Use {{args}} for the whole input or {{args.0}} for its first word.",
                                "Satu nama=nilai per baris. Gunakan {{args}} untuk seluruh input atau {{args.0}} untuk kata pertama."))
                            Field("Query",p.query,true) { update(p.copy(query=it)) }
                            Field(tr("Timeout · 1–120 seconds","Timeout · 1–120 detik"),p.timeout.toString()) { update(p.copy(timeout=it.toIntOrNull() ?: 0)) }
                            Field(tr("Error reply","Balasan jika gagal"),p.error,true) { update(p.copy(error=it)) }
                            Button({vm.tab=1}) { Text(tr("Test request","Uji permintaan")) }
                        } }
                    }
                    1 -> tester(vm,d)
                    else -> actions(vm,d)
                }
            }
        }
    }
}

private fun LazyListScope.tester(vm: ApiViewModel,d: Draft) {
    item { Panel {
        Heading(d.profile.endpoint)
        Field(tr("Command","Perintah"),vm.command) { vm.command=it }
        Field(tr("Sample message","Pesan contoh"),vm.sample,true) { vm.sample=it }
        Hint(tr("A real request uses your quota. No WhatsApp message is sent.","Permintaan asli memakai kuota. Tidak ada pesan WhatsApp yang dikirim."))
        if (vm.fetching) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(vm::cancel) { Text(tr("Cancel","Batal")) }
        } else Button(vm::fetch) { Text("Fetch API") }
    } }
    val f=vm.result ?: return
    item {
        Text("HTTP ${f.code}  ·  ${f.ms} ms  ·  ${f.size} B",color=if(f.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Hint(f.mime)
        Expand(tr("Response headers","Header respons"),f.headers)
        if(f.binary==null) Expand(tr("Raw response","Respons mentah"), f.raw)
    }
    if(f.binary!=null) item {
        Button({vm.choose(Source.RAW_BINARY,"$")}) {Text(tr("Use media file","Gunakan file media"))}
    } else if(f.tree==null) item {
        Button({vm.choose(Source.PLAIN_TEXT,"$")}) {Text(tr("Use raw text","Gunakan teks mentah"))}
    } else {
        item {
            val json by produceState("", f) {
                value=withContext(Dispatchers.Default) {Json {prettyPrint=true}.encodeToString(JsonElement.serializer(),f.tree)}
            }
            Expand(tr("Formatted JSON","Format JSON"),json)
            Heading(tr("Pick a field for reply","Pilih field balasan")+" ${vm.selected+1}")
        }
        item { key(f) { JsonNode("$","$",f.tree) {vm.choose(Source.JSON_PATH,it)} } }
    }
}
@Composable
private fun Expand(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = !open }) { Text((if (open) "− " else "+ ") + title) }
    if (open) {
        var limit by remember(text) { mutableIntStateOf(4096) }
        SelectionContainer { Text(text.take(limit).hideService(), style = MaterialTheme.typography.bodySmall) }
        if (text.length > limit) TextButton({ limit += 4096 }) { Text(tr("More","Lihat lagi")) }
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
        Text(if (size >= 0) "$label  ($size)" else "$label · ${node.jsonPrimitive.content.take(120).hideService()}",
            Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        TextButton({ choose(path) }, enabled = node != JsonNull) { Text(tr("Select","Pilih")) }
    }
    if (open && size >= 0) Column(Modifier.padding(start = if (path.length < 45) 10.dp else 0.dp)) {
        when (node) {
            is JsonObject -> node.entries.take(limit).forEach { (k,v) -> JsonNode(k, Paths.child(path,k), v, choose) }
            is JsonArray -> node.take(limit).forEachIndexed { i,v -> JsonNode("[$i]", "$path[$i]", v, choose) }
            else -> Unit
        }
        if (size > limit) TextButton({ limit += 25 }) { Text(tr("Show 25 more","Buka 25 lagi")) }
    }
}

private fun ApiViewModel.choose(source: Source, value: String) {
    val d = draft ?: return
    val updated = d.profile.actions.toMutableList()
    updated[selected] = updated[selected].copy(source = source, value = value, before = false, kind = if(source==Source.RAW_BINARY) Kind.AUTO_DETECT else updated[selected].kind)
    if (source == Source.JSON_PATH && updated[selected].source == Source.JSON_PATH &&
        d.profile.actions[selected].source == Source.BASE64) updated[selected] = updated[selected].copy(source = Source.BASE64)
    change(d.copy(profile = d.profile.copy(actions = updated)))
    tab = 2
}

private fun LazyListScope.actions(vm: ApiViewModel,d: Draft) {
    val p=d.profile
    val list=p.actions
    fun replace(next: List<Action>) {
        vm.selected=vm.selected.coerceAtMost(next.lastIndex)
        vm.change(Draft(p.copy(actions=next)))
    }
    itemsIndexed(list) { i,a ->
        fun edit(next: Action) = replace(list.toMutableList().apply { set(i,next) })
        fun move(to: Int) = replace(list.toMutableList().apply { add(to,removeAt(i)) })
        Panel {
            Heading(tr("Reply","Balasan")+" ${i+1}")
            Pick(tr("Type","Tipe"),a.kind.name,Kind.entries.map { it.name }) {
                val k=Kind.entries[it]
                val reset = k==Kind.TEXT && a.source in listOf(Source.BASE64,Source.RAW_BINARY) || k!=Kind.TEXT && a.source in listOf(Source.STATIC_TEXT,Source.TEMPLATE)
                edit(a.copy(kind=k,before=false,source=if(reset) Source.JSON_PATH else a.source, value=if(reset) "$" else a.value))
            }
            val choices=Source.entries.filter { if(a.kind==Kind.TEXT) it !in listOf(Source.RAW_BINARY,Source.BASE64) else it in listOf(Source.JSON_PATH,Source.RAW_BINARY,Source.BASE64,Source.PLAIN_TEXT) }
            Pick(tr("Source","Sumber"),a.source.name,choices.map { it.name }) {
                val src=choices[it]
                edit(a.copy(source=src,before=false,value=when(src) {
                    Source.BASE64,Source.JSON_PATH,Source.PLAIN_TEXT,Source.RAW_BINARY -> "$"
                    else -> ""
                }))
            }
            val json=a.source in listOf(Source.JSON_PATH,Source.BASE64)
            if(a.source !in listOf(Source.RAW_BINARY,Source.PLAIN_TEXT)) {
                Field(if(json) "JSON Path" else tr("Value","Nilai"),a.value,true) { edit(a.copy(value=it)) }
            }
            if(json) OutlinedButton({vm.selected=i;vm.tab=1}) {Text(tr("Pick from Fetch","Pilih dari Fetch"))}
            if(a.kind!=Kind.TEXT) {
                Hint(tr("Choose delivery in Settings. Unsupported files wait on Home. Voice notes and stickers use audio or image files.",
                    "Pilih pengiriman di Setelan. File yang tidak didukung menunggu di Beranda. Pesan suara dan stiker dikirim sebagai file audio atau gambar."))
                Field(tr("Caption","Keterangan"),a.caption,true) { edit(a.copy(caption=it)) }
                Field(tr("File name","Nama file"),a.filename) { edit(a.copy(filename=it)) }
                Field(tr("Size limit · 1–64 MB","Batas ukuran · 1–64 MB"),a.maxMb.toString()) { edit(a.copy(maxMb=it.toIntOrNull() ?: 0)) }
            } else if(a.source==Source.TEMPLATE || a.source==Source.STATIC_TEXT) {
                Toggle(tr("Before request","Sebelum permintaan"),a.before) {edit(a.copy(before=it))}
            }
            Field(tr("Delay · 0–60000 ms","Tunda · 0–60000 ms"),a.delayMs.toString()) {edit(a.copy(delayMs=it.toLongOrNull() ?: 0))}
            Toggle(tr("Continue on error","Lanjut jika gagal"),a.continueOnError) { edit(a.copy(continueOnError=it)) }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton({move(i-1)},enabled=i>0) {Text(tr("Up","Naik"))}
                TextButton({move(i+1)},enabled=i<list.lastIndex) {Text(tr("Down","Turun"))}
                TextButton({replace(list.filterIndexed { j,_ -> i!=j })},enabled=list.size>1) {Text(tr("Delete","Hapus"))}
            }
        }
    }
    item { OutlinedButton({replace(list+Action());vm.selected=list.size},enabled=list.size<10) {
        Text(tr("Add reply","Tambah balasan"))
    } }
}
private fun String.hideService() = replace(SERVICE.substringAfter("://"),"•••",ignoreCase=true)
