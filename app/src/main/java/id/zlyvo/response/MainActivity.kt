package id.zlyvo.response

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

import androidx.activity.viewModels
import androidx.navigation.compose.*
import dagger.hilt.android.AndroidEntryPoint


@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm by viewModels<BotViewModel>()
    private val api by viewModels<ApiViewModel>()
    private var granted by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        granted = packageName in NotificationManagerCompat.getEnabledListenerPackages(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val config by vm.settings.collectAsState(Options())
            AppTheme(config) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { Screens(config) } }
        }
    }

    @Composable
    private fun Screens(o: Options) {
        val nav = rememberNavController()
        val tabs = listOf(tr("Home","Beranda"),"API",tr("Rules","Aturan"),tr("Logs","Log"),tr("Settings","Setelan"))
        val icons = listOf(Icons.Default.Home, Icons.Default.Build, Icons.AutoMirrored.Filled.List, Icons.Default.DateRange, Icons.Default.Settings)
        val entry by nav.currentBackStackEntryAsState()
        val current = entry?.destination?.route ?: "0"
        val profiles by api.profiles.collectAsState()
        val names = profiles.associate { it.id to it.name }
        val rules by vm.rules.collectAsState(emptyList())
        val events by vm.events.collectAsState(emptyList())
        val history by vm.history.collectAsState(emptyList())
        val counts by vm.counts.collectAsState(emptyList())
        val ready by api.hasKey.collectAsState(false)
        val connected by Live.connected.collectAsState()
        val queued by Live.queued.collectAsState()
        val pending by api.media.pending.collectAsState()
        val progress by api.media.downloaded.collectAsState()
        var filter by rememberSaveable { mutableStateOf("") }
        var editor by remember { mutableStateOf<Rule?>(null) }
        var deleting by remember { mutableStateOf<Rule?>(null) }
        var erase by remember { mutableStateOf(false) }
        var keyDialog by remember { mutableStateOf(false) }
        fun go(i: Int) = nav.navigate(i.toString()) {
            popUpTo("0") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        fun permissions() = startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        var transfer by rememberSaveable { mutableStateOf("") }
        fun transferFile(uri: android.net.Uri?, exporting: Boolean) {
            if (uri == null) return
            transfer = "busy"
            lifecycleScope.launch {
                transfer = try {
                    if (exporting) { vm.backup.write(uri); "saved" }
                    else { vm.backup.read(uri); "restored" }
                } catch (_: Exception) { "error" }
            }
        }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
            transferFile(it,true)
        }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            transferFile(it,false)
        }
        val editing = api.browsing || api.draft != null || editor != null || keyDialog
        val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Scaffold(
            modifier = (if (editing) Modifier.clearAndSetSemantics {} else Modifier)
                .fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("mainScreen"),
            contentWindowInsets = WindowInsets(0,0,0,0),
            bottomBar = {
            if (!keyboard)
            NavigationBar(windowInsets = WindowInsets(0,0,0,0), containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(current == i.toString(), { go(i) }, { Icon(icons[i],label) },
                        label = { Text(label, maxLines = 1, softWrap = false,
                            style = MaterialTheme.typography.labelSmall) })
                }
            }
        }) { inset ->
            NavHost(nav,"0",Modifier.fillMaxSize().padding(inset).consumeWindowInsets(inset).grid()) {
                tabs.indices.forEach { i ->
                    composable(i.toString()) {
                        LazyColumn(Modifier.fillMaxSize().testTag("page$i"), contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (i == 0) Icon(painterResource(R.drawable.bot_mark),null,
                                        Modifier.size(44.dp).clip(MaterialTheme.shapes.extraLarge)
                                            .background(MaterialTheme.colorScheme.primary).padding(6.dp),
                                        tint = MaterialTheme.colorScheme.onPrimary)
                                    Text(if (i == 0) "WA Bot Engine" else tabs[i], style = MaterialTheme.typography.headlineMedium)
                                }
                            }
                            when (i) {
                                0 -> {
                                    item { Panel {
                                        Toggle(tr("Auto reply","Balasan otomatis"),o.active,vm::activate)
                                        Hint(if (connected) tr("●  Connected","●  Terhubung") else tr("○  Listener disconnected","○  Listener terputus"))
                                        if (!granted) {
                                            Hint(tr("Android grants access to notifications. Only WhatsApp and Business are processed.",
                                                "Android memberi akses notifikasi. Hanya WhatsApp dan Business yang diproses."))
                                            Button({ permissions() }) { Text(tr("Allow notifications","Izinkan akses notifikasi")) }
                                        }
                                        if (!ready) OutlinedButton({ go(4) }) { Text(tr("Set up API key","Pasang kunci API")) }
                                    } }
                                    if (progress != null) item { Panel {
                                        Heading(tr("Downloading","Mengunduh") + " · ${(progress ?: 0)/1024} KB")
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                    } }
                                    if (pending.isNotEmpty()) item {
                                        Heading(tr("Ready to share","Siap dibagikan") + " · ${pending.size}")
                                    }
                                    items(pending, key={ it.file.path }) { MediaCard(it, api.media) }
                                    item {
                                        Panel {
                                            Heading(tr("Activity","Aktivitas") + " · ${o.days} " + tr("days","hari"))
                                            val stats = counts.associate { it.status to it.total }
                                            val metrics = listOf(tr("Incoming","Masuk") to "INCOMING", tr("Matched","Cocok") to "MATCH",
                                                tr("Dispatched","Diteruskan") to "DISPATCHED", tr("API errors","API gagal") to "API_ERROR")
                                            metrics.chunked(2).forEach { pair ->
                                                Row {
                                                    pair.forEach { (label, status) ->
                                                        Column(Modifier.weight(1f)) {
                                                            Text((stats[status] ?: 0).toString(), style = MaterialTheme.typography.headlineMedium)
                                                            Hint(label)
                                                        }
                                                    }
                                                }
                                            }
                                            HorizontalDivider()
                                            Text("API · ${profiles.count { it.enabled }}     ${tabs[2]} · ${rules.count { it.enabled }}     ${tr("Queue","Antrean")} · $queued")
                                            events.firstOrNull()?.let { Hint("${it.status}  ${it.command}") }
                                        }
                                    }
                                }
                                1 -> apiList(profiles,api,rules,ready,{ go(4) }) { editor = it }
                                2 -> {
                                    item { Button({ editor = Rule(keyword="",reply="") },Modifier.fillMaxWidth()) {
                                        Text(tr("Add rule","Tambah aturan"))
                                    } }
                                    if (rules.isEmpty()) item { Panel { Hint(tr("Create a local reply or link an API profile.","Buat balasan lokal atau hubungkan profil API.")) } }
                                    items(rules,key={it.id}) { r -> Panel {
                                        Toggle(r.name.ifBlank { r.keyword }, r.enabled) {
                                            if (it && r.approvedFor != r.api) editor=r else vm.save(r.copy(enabled=it))
                                        }
                                        Hint("${r.mode.title()}  ·  ${r.keyword}  ·  P${r.priority}")
                                        Text(if (r.api.isEmpty()) r.reply else "API · " + (names[r.api] ?: "—"))
                                        Row {
                                            TextButton({ editor=r }) { Text(tr("Edit","Ubah")) }
                                            TextButton({ deleting=r }) { Text(tr("Delete","Hapus"),color=MaterialTheme.colorScheme.error) }
                                        }
                                    } }
                                }
                                3 -> {
                                    item { Field(tr("Search status, date, rule or API","Cari status, tanggal, aturan atau API"),filter) { filter=it } }
                                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.getDefault())
                                    val lines = events.map {
                                        "${fmt.format(Date(it.time))} · ${it.status}\n${it.command} ${names[it.api].orEmpty()}" +
                                            if (it.duration>0) " · ${it.duration} ms" else ""
                                    }.filter { it.contains(filter,true) }
                                    if (lines.isEmpty()) item { Hint(tr("No matching events","Tidak ada aktivitas yang cocok")) }
                                    items(lines) { line -> Panel { Text(line) } }
                                    if (filter.isBlank() && history.isNotEmpty()) {
                                        item { Heading(tr("Reply history","Riwayat balasan")) }
                                        items(history) { h -> Panel {
                                            Text("${h.keyword} · " + if(h.business) "Business" else "WhatsApp")
                                            Hint(fmt.format(Date(h.time)) + if (h.sent) " · DISPATCHED" else " · —")
                                        } }
                                    }
                                }
                                else -> {
                                    item { Panel {
                                        Heading(tr("Appearance","Tampilan"))
                                        fun limits(next: Options) { lifecycleScope.launch { applyLimits(next) } }
                                        val langs = listOf("English","Bahasa Indonesia")
                                        Pick(tr("Language","Bahasa"),langs[if(o.indonesian) 1 else 0],langs) { limits(o.copy(indonesian=it==1)) }
                                        val themes = listOf(tr("System","Sistem"),tr("Light","Terang"),tr("Dark","Gelap"))
                                        Pick(tr("Theme","Tema"),themes[o.theme],themes) { lifecycleScope.launch { saveTheme(it) } }
                                    } }
                                    item { Panel {
                                        Heading("API key")
                                        Hint(if(ready) tr("Saved on this device","Tersimpan di perangkat") else tr("No key saved","Kunci belum disimpan"))
                                        Button({ keyDialog=true }) { Text(if(ready) tr("Manage key","Kelola kunci") else tr("Add API key","Tambah kunci API")) }
                                        Hint(tr("One key for all profiles. Matching message data is sent to the service.",
                                            "Satu kunci untuk semua profil. Data pesan yang cocok dikirim ke layanan."))
                                        if (api.warning.isNotBlank()) ErrorBanner(api.warning)
                                    } }
                                    item { Panel {
                                        fun limits(next: Options) { lifecycleScope.launch { applyLimits(next) } }
                                        Heading(tr("Media delivery","Pengiriman media"))
                                    Toggle(tr("Try direct file reply","Coba balas file langsung"),o.directMedia) {
                                        limits(o.copy(directMedia=it))
                                    }
                                    Hint(tr("Needs attachment support in the WhatsApp notification. Otherwise the file waits on Home.",
                                        "Perlu dukungan lampiran di notifikasi WhatsApp. Jika tidak tersedia, file menunggu di Beranda."))
                                    if (o.directMedia) {
                                        Toggle(tr("Send link if unsupported","Kirim tautan jika tidak didukung"),o.linkFallback) {
                                            limits(o.copy(linkFallback=it))
                                        }
                                        Hint(tr("Shares the original HTTPS media URL with the chat. Signed links may grant access.",
                                            "Mengirim URL HTTPS asli ke chat. Tautan bertanda tangan dapat memberi akses."))
                                    }
                                } }
                                item { Panel {
                                    Heading(tr("Configuration","Konfigurasi"))
                                    Hint(tr("JSON includes profiles, rules and contact filters. Keep it private. API key, logs and consent are excluded.",
                                        "JSON berisi profil, aturan dan filter kontak. Simpan secara pribadi. Kunci API, log dan izin tidak disertakan."))
                                    OutlinedButton({ exporter.launch("WA-Bot-Engine-config.json") }, enabled=transfer!="busy") {
                                        Text(tr("Export configuration","Ekspor konfigurasi"))
                                    }
                                    OutlinedButton({ importer.launch(arrayOf("application/json","text/plain")) }, enabled=transfer!="busy") {
                                        Text(tr("Import as inactive copies","Impor sebagai salinan nonaktif"))
                                    }
                                    when (transfer) {
                                        "busy" -> LinearProgressIndicator(Modifier.fillMaxWidth())
                                        "saved" -> Text(tr("Export complete","Ekspor selesai"))
                                        "restored" -> Text(tr("Imported. Review and enable profiles and rules.","Berhasil diimpor. Periksa dan aktifkan profil serta aturan."))
                                        "error" -> Text(tr("Check the file, configuration and embedded secrets.","Periksa file, konfigurasi dan data rahasia."),color=MaterialTheme.colorScheme.error)
                                    }
                                } }
                                item { Panel {
                                    fun limits(next: Options) { lifecycleScope.launch { applyLimits(next) } }
                                    Toggle(tr("Auto reply","Balasan otomatis"),o.active,vm::activate)
                                        Toggle("WhatsApp",o.regular) { limits(o.copy(regular=it)) }
                                        Toggle("WhatsApp Business",o.business) { limits(o.copy(business=it)) }
                                        var seconds by remember(o.seconds) { mutableStateOf(o.seconds.toString()) }
                                        Field(tr("Cooldown in seconds","Jeda dalam detik"),seconds) { seconds=it }
                                        Button({ lifecycleScope.launch { setDelay(seconds.toInt()) } },
                                            enabled = seconds.toIntOrNull() in 1..86400 && seconds != o.seconds.toString()) { Text(tr("Save cooldown","Simpan jeda")) }
                                        Pick(tr("Concurrency","Paralel"),o.parallel.toString(),(1..5).map { it.toString() }) { limits(o.copy(parallel=it+1)) }
                                        val days=listOf(1,3,7,14,30)
                                        Pick(tr("Log retention (days)","Retensi log (hari)"),o.days.toString(),days.map { it.toString() }) { limits(o.copy(days=days[it])) }
                                        val exempt = getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
                                        Hint(if (exempt) tr("Battery unrestricted","Baterai tanpa batasan") else tr("Battery optimization on","Optimasi baterai aktif"))
                                        TextButton({ permissions() }) { Text(tr("Notification access","Akses notifikasi")) }
                                        TextButton({ erase=true }) { Text(tr("Erase all data","Hapus semua data"),color=MaterialTheme.colorScheme.error) }
                                        Hint("WA Bot Engine · 3.1")
                                    } }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (api.browsing) CatalogScreen(api) else api.draft?.let { ApiEditor(api,it) }
        editor?.let { RuleEditor(it,names,{ editor=null }) { vm.save(it); editor=null } }
        deleting?.let { r -> Confirm(tr("Delete this rule?","Hapus aturan ini?"),{ deleting=null }) { vm.delete(r); deleting=null } }
        if (erase) Confirm(tr("Permanently erase all app data?","Hapus permanen semua data aplikasi?"), { erase=false }) {
            getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
        }
        if (keyDialog) {
            var key by remember { mutableStateOf("") }
            FullEditor({ keyDialog=false },"API key",{ api.key(key); keyDialog=false },key.isNotBlank()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Field(tr("Paste your key","Tempel kunci"),key,secret=true) { key=it }
                    if (ready) TextButton({ api.key(""); keyDialog=false }) { Text(tr("Remove saved key","Hapus kunci tersimpan")) }
                }
            }
        }
    }

    @Composable private fun MediaCard(item: Attachment, queue: MediaQueue) {
        var error by remember { mutableStateOf(false) }
        Panel {
            Heading(item.file.name)
            Text(item.recipient + if(item.pkg==BUSINESS) " · Business" else " · WhatsApp")
            Hint(item.mime + " · " + tr("Check the recipient in WhatsApp before sending.","Periksa penerima di WhatsApp sebelum mengirim."))
            if (item.caption.isNotBlank()) Text(item.caption)
            if (error) Text(tr("File or app unavailable","File atau aplikasi tidak tersedia"))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Button({
                    runCatching { shareMedia(this@MainActivity,item) }.onSuccess {
                        queue.discard(item,false)
                    }.onFailure { error=true }
                }) { Text(tr("Open WhatsApp","Buka WhatsApp")) }
                TextButton({ queue.discard(item,true) }) { Text(tr("Discard","Buang")) }
            }
        }
    }
}

@Composable fun Confirm(title: String, dismiss: () -> Unit, accept: () -> Unit) {
    AlertDialog(onDismissRequest=dismiss,title={ Text(title) },
        confirmButton={ TextButton(accept) { Text(tr("Delete","Hapus")) } },
        dismissButton={ TextButton(dismiss) { Text(tr("Cancel","Batal")) } })
}
