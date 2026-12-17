package id.zlyvo.response

import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Color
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

    private var exempt by mutableStateOf(false)

    private fun openBatterySettings() {
        val screens = listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in screens) {
            try {
                startActivity(intent)
                return
            } catch (_: android.content.ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
    }

    override fun onResume() {
        super.onResume()
        exempt = getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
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
        val chat by api.saved.collectAsState()
        val ready = chat?.valid == true
        val names = chat?.takeIf { it.valid }?.let { mapOf(it.id to "AI · " + it.model) }.orEmpty()
        val rules by vm.rules.collectAsState(emptyList())
        val events by vm.events.collectAsState(emptyList())
        val history by vm.history.collectAsState(emptyList())
        val counts by vm.counts.collectAsState(emptyList())
        val connected by Live.connected.collectAsState()
        val queued by Live.queued.collectAsState()
        var filter by rememberSaveable { mutableStateOf("") }
        var editor by remember { mutableStateOf<Rule?>(null) }
        var deleting by remember { mutableStateOf<Rule?>(null) }
        var erase by remember { mutableStateOf(false) }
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
        val editing = api.draft != null || editor != null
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
                                            .background(Color(0xFF101010)).padding(6.dp),
                                        tint = Color.White)
                                    Text(if (i == 0) "WA Bot Engine" else tabs[i], style = MaterialTheme.typography.headlineMedium)
                                }
                            }
                            when (i) {
                                0 -> {
                                    item { Panel {
                                        Toggle(tr("Auto reply","Balasan otomatis"),o.active,vm::activate)
                                        ServiceStatus(o, granted, connected, queued)
                                        if (!granted) {
                                            Hint(tr("Android grants access to notifications. Only WhatsApp and Business are processed.",
                                                "Android memberi akses notifikasi. Hanya WhatsApp dan Business yang diproses."))
                                            Button({ permissions() }) { Text(tr("Allow notifications","Izinkan akses notifikasi")) }
                                        }
                                        if (!ready) OutlinedButton({ go(1) }) { Text(tr("Set up AI","Atur AI")) }
                                    } }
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
                                            Text("API · ${names.size}     ${tabs[2]} · ${rules.count { it.enabled && (it.api.isEmpty() || it.api in names) }}     ${tr("Queue","Antrean")} · $queued")
                                            events.firstOrNull()?.let { Hint("${it.status}  ${it.command}") }
                                        }
                                    }
                                }
                                1 -> {
                                    item { Panel {
                                        Heading("AI")
                                        Hint(tr("OpenAI-compatible · Text replies only", "Kompatibel OpenAI · Hanya balasan teks"))
                                        chat?.let { Text(it.model + " · " + it.effort); Hint(it.endpoint) }
                                        Button({ api.edit(chat ?: ChatConfig()) }) {
                                            Text(tr("Configure API","Atur API"))
                                        }
                                        if (ready) OutlinedButton({
                                            editor = Rule(keyword=".ai",reply="",trigger="STARTS_WITH",api=names.keys.single())
                                        }) { Text(tr("Create rule","Buat aturan")) }
                                    } }
                                    items(rules.filter { it.api in names }) { r ->
                                        TextButton({ editor=r }) {
                                            Text(tr("Edit rule","Ubah aturan") + " · " + r.name.ifBlank { r.keyword })
                                        }
                                    }
                                }
                                2 -> {
                                    item { Button({ editor = Rule(keyword="",reply="") },Modifier.fillMaxWidth()) {
                                        Text(tr("Add rule","Tambah aturan"))
                                    } }
                                    if (rules.isEmpty()) item { Panel { Hint(tr("Create a local reply or connect AI.","Buat balasan lokal atau hubungkan AI.")) } }
                                    items(rules,key={it.id}) { r -> Panel {
                                        Toggle(r.name.ifBlank { r.keyword }, r.enabled && (r.api.isEmpty() || r.api in names)) {
                                            if (it && (r.approvedFor != r.api || r.api.isNotEmpty() && r.api !in names)) editor=r else vm.save(r.copy(enabled=it))
                                        }
                                        Hint("${r.mode.title()}  ·  ${r.keyword}  ·  P${r.priority}")
                                        Text(if (r.api.isEmpty()) r.reply else "API · " + (names[r.api] ?: tr("Relink required","Hubungkan ulang")))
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
                                    Heading(tr("Excluded groups","Pengecualian grup"))
                                    Hint(tr("All rules skip these groups. Enter one exact group name per line, ignoring case.",
                                        "Semua aturan melewati grup ini. Isi satu nama lengkap per baris, tanpa membedakan huruf besar dan kecil."))
                                    var groups by remember(o.excludedGroups) { mutableStateOf(o.excludedGroups) }
                                    Field(tr("Group names","Nama grup"), groups, multi = true) { groups = it }
                                    Button({ lifecycleScope.launch { excludeGroups(groups) } }, enabled = groups != o.excludedGroups) {
                                        Text(tr("Save exclusions","Simpan pengecualian"))
                                    }
                                } }
                                item { Panel {
                                    Toggle(tr("AI conversation memory","Memori percakapan AI"), o.memory, vm::memory)
                                    Hint(tr("Save up to 6 AI exchanges per chat for 24 hours and send them to the selected API. Group members share context. Turning this off clears memory.",
                                        "Simpan hingga 6 tanya jawab AI per chat selama 24 jam dan kirim ke API pilihan. Konteks grup dipakai bersama. Matikan untuk menghapus memori."))
                                } }
                                item { Panel {
                                    Heading(tr("Configuration","Konfigurasi"))
                                    Hint(tr("JSON includes API settings, rules and contact filters. Keep it private. API key, logs and consent are excluded.",
                                        "JSON berisi setelan API, aturan dan filter kontak. Simpan secara pribadi. Kunci API, log dan izin tidak disertakan."))
                                    OutlinedButton({ exporter.launch("WA-Bot-Engine-config.json") }, enabled=transfer!="busy") {
                                        Text(tr("Export configuration","Ekspor konfigurasi"))
                                    }
                                    OutlinedButton({ importer.launch(arrayOf("application/json","text/plain")) }, enabled=transfer!="busy") {
                                        Text(tr("Import as inactive copies","Impor sebagai salinan nonaktif"))
                                    }
                                    when (transfer) {
                                        "busy" -> LinearProgressIndicator(Modifier.fillMaxWidth())
                                        "saved" -> Text(tr("Export complete","Ekspor selesai"))
                                        "restored" -> Text(tr("Imported. Review rules and API key.","Berhasil diimpor. Periksa aturan dan kunci API."))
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
                                        Hint(if (exempt) tr("Battery unrestricted","Baterai tanpa batasan") else tr("Battery optimization on","Optimasi baterai aktif"))
                                        if (!exempt) Hint(tr("Select All apps → WA Bot Engine → Don’t optimize.",
                                            "Pilih Semua aplikasi → WA Bot Engine → Jangan optimalkan."))
                                        OutlinedButton(::openBatterySettings, Modifier.testTag("batterySettings")) {
                                            Text(if (exempt) tr("Manage battery settings","Kelola setelan baterai")
                                                else tr("Disable battery optimization","Matikan optimasi baterai"))
                                        }
                                        TextButton({ permissions() }) { Text(tr("Notification access","Akses notifikasi")) }
                                        TextButton({ erase=true }) { Text(tr("Erase all data","Hapus semua data"),color=MaterialTheme.colorScheme.error) }
                                        Hint("WA Bot Engine · 4.1")
                                    } }
                                }
                            }
                        }
                    }
                }
            }
        }
        api.draft?.let { ApiEditor(api,it) }
        editor?.let { RuleEditor(it,names,{ editor=null }) { vm.save(it); editor=null } }
        deleting?.let { r -> Confirm(tr("Delete this rule?","Hapus aturan ini?"),{ deleting=null }) { vm.delete(r); deleting=null } }
        if (erase) Confirm(tr("Permanently erase all app data?","Hapus permanen semua data aplikasi?"), { erase=false }) {
            getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
        }
    }
}

@Composable
private fun ServiceStatus(o: Options, granted: Boolean, connected: Boolean, queued: Int) {
    val running = o.active && granted && connected && (o.regular || o.business)
    val label = when {
        !o.active -> tr("Service off","Layanan nonaktif")
        !granted -> tr("Notification access needed","Perlu akses notifikasi")
        !connected -> tr("Listener disconnected","Listener terputus")
        !o.regular && !o.business -> tr("Select a WhatsApp app","Pilih aplikasi WhatsApp")
        queued > 0 -> tr("Processing messages","Memproses pesan")
        else -> tr("Service active","Layanan aktif")
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (running) {
            val pulse = rememberInfiniteTransition(label = "service")
            val phase by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "pulse")
            Canvas(Modifier.size(24.dp)) {
                val green = Color(0xFF20B981)
                drawCircle(green.copy(alpha = 0.5f * (1 - phase)), (5 + 7 * phase).dp.toPx())
                drawCircle(green, 4.dp.toPx())
            }
        } else {
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            Canvas(Modifier.size(24.dp)) { drawCircle(color, 4.dp.toPx()) }
        }
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable fun Confirm(title: String, dismiss: () -> Unit, accept: () -> Unit) {
    AlertDialog(onDismissRequest=dismiss,title={ Text(title) },
        confirmButton={ TextButton(accept) { Text(tr("Delete","Hapus")) } },
        dismissButton={ TextButton(dismiss) { Text(tr("Cancel","Batal")) } })
}
