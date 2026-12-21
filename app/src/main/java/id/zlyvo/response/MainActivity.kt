package id.zlyvo.response

import android.content.Intent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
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


// Android 8 storage providers may report JSON as application/octet-stream or an unknown type.
// Use a single wildcard without EXTRA_MIME_TYPES. Backup.read validates the bounded payload.
class BackupPicker : androidx.activity.result.contract.ActivityResultContract<Unit, android.net.Uri?>() {
    override fun createIntent(context: android.content.Context, input: Unit) =
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")

    override fun parseResult(resultCode: Int, intent: Intent?) =
        intent?.data?.takeIf { resultCode == android.app.Activity.RESULT_OK && it.scheme == "content" }
}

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
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(true)
        val sounds = runCatching { ServiceSounds(applicationContext) }.getOrNull()
        setContent {
            DisposableEffect(Unit) { onDispose { sounds?.release() } }
            var launching by rememberSaveable { mutableStateOf(savedInstanceState == null) }
            val loaded by vm.settings.collectAsState<Options, Options?>(null)
            val config = loaded ?: Options()
            val selected by remember { accentName }.collectAsState(null)
            AppTheme(config, resolveAccent(selected)) {
                if (launching) {
                    LaunchScreen(loaded != null) { launching = false }
                } else {
                    Box(
                        Modifier.fillMaxSize()
                            .background(navigationSurface(MaterialTheme.colorScheme.background))
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        if (LocalGlass.current) GlassBackground()
                        Screens(config, selected, sounds)
                    }
                }
            }
        }
    }

    @Composable
    private fun Screens(o: Options, selected: String?, sounds: ServiceSounds?) {
        val nav = rememberNavController()
        val tabs = listOf(tr("Home","Beranda"),"API",tr("Rules","Aturan"),tr("Logs","Log"),tr("Settings","Setelan"))
        val entry by nav.currentBackStackEntryAsState()
        val current = entry?.destination?.route ?: "0"
        val savedAi by api.saved.collectAsState()
        val ai = api.pending ?: savedAi
        val chat = ai.available.firstOrNull()
        val ready = chat != null
        val names = ai.names()
        val rules by vm.rules.collectAsState(emptyList())
        val events by vm.events.collectAsState(emptyList())
        val history by vm.history.collectAsState(emptyList())
        val counts by vm.counts.collectAsState(emptyList())
        val connected by Live.connected.collectAsState()
        val queued by Live.queued.collectAsState()
        var filter by rememberSaveable { mutableStateOf("") }
        var editor by remember { mutableStateOf<Rule?>(null) }
        var deleting by remember { mutableStateOf<Rule?>(null) }
        var clearLogs by remember { mutableStateOf(false) }
        var clearFailed by remember { mutableStateOf(false) }
        var erase by remember { mutableStateOf(false) }
        fun go(i: Int) = nav.navigate(i.toString()) {
            popUpTo("0") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        fun permissions() = startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        var transfer by rememberSaveable { mutableStateOf("") }
        var file by remember { mutableStateOf<android.net.Uri?>(null) }
        var exporting by rememberSaveable { mutableStateOf(false) }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
            exporting = true
            file = it
        }
        val importer = rememberLauncherForActivityResult(BackupPicker()) {
            exporting = false
            file = it
        }
        file?.let { uri ->
            var password by remember { mutableStateOf("") }
            var repeatPassword by remember { mutableStateOf("") }
            val title = if (exporting) tr("Encrypt backup","Enkripsi cadangan") else tr("Restore backup","Pulihkan cadangan")
            AlertDialog(onDismissRequest = { file = null }, title = { Text(title) }, text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Hint(if (exporting) tr("Use at least 8 characters. You need this password to restore API keys and rules.",
                        "Gunakan minimal 8 karakter. Simpan sandi untuk memulihkan kunci API dan aturan.")
                    else tr("Encrypted backups replace all APIs and the shared instruction, and disable existing AI rules. Leave blank only for legacy backups.",
                        "Cadangan terenkripsi mengganti semua API dan instruksi bersama serta menonaktifkan aturan AI lama. Kosongkan hanya untuk cadangan lama."))
                    Field(tr("Password","Kata sandi"),password,secret = true) { password = it }
                    if (exporting) Field(tr("Repeat password","Ulangi sandi"),repeatPassword,secret = true) { repeatPassword = it }
                }
            }, confirmButton = {
                Button({
                    val secret = password
                    file = null
                    transfer = "busy"
                    lifecycleScope.launch {
                        transfer = try {
                            if (exporting) { vm.backup.write(uri, secret); "saved" }
                            else { vm.backup.read(uri, secret); "restored" }
                        } catch (_: Exception) { "error" }
                    }
                }, enabled = !exporting || password.length >= 8 && password == repeatPassword) { Text(title) }
            }, dismissButton = { TextButton({ file = null }) { Text(tr("Cancel","Batal")) } })
        }
        val editing = api.draft != null || editor != null
        val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Scaffold(
            containerColor = if (LocalGlass.current) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = (if (editing) Modifier.clearAndSetSemantics {} else Modifier)
                .fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("mainScreen"),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!keyboard) TabBar(tabs, current, ::go)
            }
        ) { inset ->
            NavHost(
                nav, "0", Modifier.fillMaxSize().padding(inset).consumeWindowInsets(inset),
                enterTransition = {
                    val forward = targetState.destination.route.orEmpty() > initialState.destination.route.orEmpty()
                    slideInHorizontally(tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing)) {
                        if (forward) it else -it
                    }
                },
                exitTransition = {
                    val forward = targetState.destination.route.orEmpty() > initialState.destination.route.orEmpty()
                    slideOutHorizontally(tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing)) {
                        if (forward) -it else it
                    }
                }
            ) {
                tabs.indices.forEach { i ->
                    composable(i.toString()) {
                        LazyColumn(
                            Modifier.fillMaxSize().testTag("page$i"),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (i == 0) BotLogo(38)
                                    Text(
                                        if (i == 0) "WA Bot Engine" else tabs[i],
                                        Modifier.weight(1f),
                                        style = if (i == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium
                                    )
                                    if (i == 3 && (events.isNotEmpty() || history.isNotEmpty())) {
                                        TextButton({ clearLogs = true }) {
                                            Text(tr("Clear logs", "Hapus log"), color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    if (i == 0) IconButton(
                                        { editor = Rule(keyword = "", reply = "") },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = surfaceColor(),
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Icon(Icons.Default.Add, tr("Quick rule", "Aturan baru"))
                                    }
                                }
                            }
                            when (i) {
                                0 -> {
                                    item {
                                        ServicePanel(o, granted, connected, queued, { active ->
                                            vm.activate(active)
                                            sounds?.play(active)
                                        }, ::permissions) { go(4) }
                                    }
                                    item {
                                        val active = rules.count { it.enabled && (it.api.isEmpty() || it.api in names) }
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            ActionRow(
                                                R.drawable.line_api,
                                                if (ready) chat?.model.orEmpty() else tr("Set up AI", "Atur AI"),
                                                if (ready) "API · " + ai.available.size else tr("Connect a text model", "Hubungkan model teks"),
                                                active = ready
                                            ) { go(1) }
                                            ActionRow(
                                                R.drawable.line_rules,
                                                tr("Active rules", "Aturan aktif") + " · " + active,
                                                tr("Queue", "Antrean") + " · " + queued,
                                                active = active > 0
                                            ) { go(2) }
                                        }
                                    }
                                    item {
                                        Metrics(counts.associate { it.status to it.total }, o.days, events) {
                                            filter = it; go(3)
                                        }
                                    }
                                    events.firstOrNull()?.let { e ->
                                        item {
                                            ActionRow(
                                                R.drawable.line_logs,
                                                tr("Latest event", "Aktivitas terakhir"),
                                                listOf(e.status, e.command, formatTimestamp(e.time))
                                                    .filter { it.isNotBlank() }.joinToString(" · ")
                                            ) {
                                                filter = ""; go(3)
                                            }
                                        }
                                    }
                                }
                                1 -> {
                                    item { ApiPriority(api, ai) }
                                    if (ready) item {
                                        ActionRow(
                                            R.drawable.line_rules,
                                            tr("Create rule", "Buat aturan"),
                                            tr("Start with .ai", "Mulai dengan .ai"),
                                            active = true
                                        ) {
                                            editor = Rule(keyword = ".ai", reply = "", trigger = "STARTS_WITH", api = "AI")
                                        }
                                    } else item {
                                        EmptyPanel(
                                            tr("Ready to connect?", "Siap terhubung?"),
                                            tr(
                                                "Set up your model, test the connection, then link a rule.",
                                                "Atur model, uji koneksi, lalu hubungkan aturan."
                                            )
                                        )
                                    }
                                    items(rules.filter { it.api in names }) { r ->
                                        ActionRow(
                                            R.drawable.line_rules,
                                            tr("Edit rule", "Ubah aturan") + " · " + r.name.ifBlank { r.keyword },
                                            r.keyword,
                                            active = r.enabled
                                        ) { editor = r }
                                    }
                                }
                                2 -> {
                                    item {
                                        Button(
                                            { editor = Rule(keyword = "", reply = "") },
                                            Modifier.fillMaxWidth().heightIn(min = 50.dp)
                                        ) {
                                            Text(tr("Add rule", "Tambah aturan"))
                                        }
                                    }
                                    if (rules.isEmpty()) item {
                                        EmptyPanel(
                                            tr("No rules yet", "Belum ada aturan"),
                                            tr("Choose a trigger and a local or AI reply.", "Pilih pemicu dan balasan lokal atau AI.")
                                        )
                                    }
                                    items(rules, key = { it.id }) { r ->
                                        Panel {
                                            Toggle(
                                                r.name.ifBlank { r.keyword },
                                                r.enabled && (r.api.isEmpty() || r.api in names)
                                            ) {
                                                if (it && (r.approvedFor != r.api || r.api.isNotEmpty() && r.api !in names)) {
                                                    editor = r.copy(enabled = true)
                                                } else vm.save(r.copy(enabled = it))
                                            }
                                            Hint("${r.mode.title()}  ·  ${r.keyword}  ·  P${r.priority}")
                                            Text(
                                                if (r.api.isEmpty()) r.reply
                                                else "API · " + (names[r.api] ?: tr("Relink required", "Hubungkan ulang")),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                TextButton({ editor = r }) { Text(tr("Edit", "Ubah")) }
                                                TextButton({ deleting = r }) {
                                                    Text(tr("Delete", "Hapus"), color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                                3 -> {
                                    if (clearFailed) item {
                                        Hint(tr("Could not clear logs. Try again.", "Log gagal dihapus. Coba lagi."))
                                    }
                                    item {
                                        Field(tr("Search status, date, rule or API", "Cari status, tanggal, aturan atau API"), filter) {
                                            filter = it
                                        }
                                    }
                                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                                    val lines = events.map {
                                        Triple(
                                            it.status,
                                            fmt.format(Date(it.time)),
                                            ("${it.command} ${names[it.api].orEmpty()}" +
                                                if (it.duration > 0) " · ${it.duration} ms" else "").trim()
                                        )
                                    }.filter { (status, stamp, detail) ->
                                        "$stamp · $status\n$detail".contains(filter, true)
                                    }
                                    if (lines.isEmpty()) item {
                                        EmptyPanel(
                                            tr("No matching events", "Tidak ada aktivitas yang cocok"),
                                            if (filter.isBlank()) tr("Your bot’s activity will appear here.", "Aktivitas bot akan tampil di sini.")
                                            else tr("Try a different search.", "Coba pencarian lain.")
                                        )
                                    }
                                    items(lines) { (status, stamp, detail) ->
                                        val dotColor = when (status) {
                                            "DISPATCHED" -> Color(0xFF20B486)
                                            "API_ERROR" -> MaterialTheme.colorScheme.error
                                            "MATCH" -> MaterialTheme.colorScheme.tertiary
                                            else -> Color(0xFF84D6FF)
                                        }
                                        Panel {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    Modifier.size(9.dp)
                                                        .background(dotColor, androidx.compose.foundation.shape.CircleShape)
                                                )
                                                Text(status, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                            }
                                            Hint(listOf(stamp, detail).filter { it.isNotBlank() }.joinToString("  ·  "))
                                        }
                                    }
                                    if (filter.isBlank() && history.isNotEmpty()) {
                                        item { Heading(tr("Reply history", "Riwayat balasan")) }
                                        items(history) { h ->
                                            Panel {
                                                Text(
                                                    "${h.keyword} · " + if (h.business) "Business" else "WhatsApp",
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Hint(fmt.format(Date(h.time)) + if (h.sent) " · DISPATCHED" else " · —")
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    item {
                                        Panel(tr("Appearance", "Tampilan")) {
                                            fun limits(next: Options) { lifecycleScope.launch { applyLimits(next) } }
                                            ThemePicker(o.themeMode) { lifecycleScope.launch { saveThemeMode(it) } }
                                            PersonalizeControls(
                                                o,
                                                onFont = { lifecycleScope.launch { saveSystemFont(it) } },
                                                onShape = { lifecycleScope.launch { saveCardShape(it) } },
                                                onScale = { lifecycleScope.launch { saveTextScale(it) } }
                                            )
                                            val langs = listOf("English", "Bahasa Indonesia")
                                            Pick(tr("Language", "Bahasa"), langs[if (o.indonesian) 1 else 0], langs) {
                                                limits(o.copy(indonesian = it == 1))
                                            }
                                            AccentPicker(selected) { lifecycleScope.launch { saveAccent(it) } }
                                        }
                                    }
                                    item { WatermarkPanel() }
                                    item {
                                        Panel {
                                            Toggle(tr("AI conversation memory", "Memori percakapan AI"), o.memory, set = vm::memory)
                                            Hint(
                                                tr(
                                                    "Save up to 6 AI exchanges per chat for 24 hours and send them to the selected API. Group members share context. Turning this off clears memory.",
                                                    "Simpan hingga 6 tanya jawab AI per chat selama 24 jam dan kirim ke API pilihan. Konteks grup dipakai bersama. Matikan untuk menghapus memori."
                                                )
                                            )
                                        }
                                    }
                                    item {
                                        Panel(tr("Configuration", "Konfigurasi")) {
                                            Hint(
                                                tr(
                                                    "Password-protected backup includes API keys, priority, shared instruction, rules and contact filters. Logs and chats are excluded.",
                                                    "Cadangan bersandi berisi kunci API, prioritas, instruksi bersama, aturan dan filter kontak. Log dan chat tidak disertakan."
                                                )
                                            )
                                            OutlinedButton(
                                                { exporter.launch("WA-Bot-Engine-config.json") },
                                                Modifier.fillMaxWidth(),
                                                enabled = transfer != "busy",
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Text(tr("Export configuration", "Ekspor konfigurasi"))
                                            }
                                            OutlinedButton(
                                                { importer.launch(Unit) },
                                                Modifier.fillMaxWidth(),
                                                enabled = transfer != "busy",
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Text(tr("Import configuration", "Impor konfigurasi"))
                                            }
                                            when (transfer) {
                                                "busy" -> LinearProgressIndicator(Modifier.fillMaxWidth())
                                                "saved" -> Text(tr("Export complete", "Ekspor selesai"))
                                                "restored" -> Text(tr("Imported. Review rules and API key.", "Berhasil diimpor. Periksa aturan dan kunci API."))
                                                "error" -> Text(tr("Check the file and password.", "Periksa file dan kata sandi."), color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                    item {
                                        Panel(tr("Messaging", "Pesan")) {
                                            fun limits(next: Options) { lifecycleScope.launch { applyLimits(next) } }
                                            Toggle("WhatsApp", o.regular) { limits(o.copy(regular = it)) }
                                            Toggle("WhatsApp Business", o.business) { limits(o.copy(business = it)) }
                                            var seconds by remember(o.seconds) { mutableStateOf(o.seconds.toString()) }
                                            Field(tr("Cooldown in seconds", "Jeda dalam detik"), seconds) { seconds = it }
                                            Button(
                                                { lifecycleScope.launch { setDelay(seconds.toInt()) } },
                                                enabled = seconds.toIntOrNull() in 1..86400 && seconds != o.seconds.toString()
                                            ) { Text(tr("Save cooldown", "Simpan jeda")) }
                                            Pick(tr("Concurrency", "Paralel"), o.parallel.toString(), (1..5).map { it.toString() }) {
                                                limits(o.copy(parallel = it + 1))
                                            }
                                            val days = listOf(1, 3, 7, 14, 30)
                                            Pick(tr("Log retention (days)", "Retensi log (hari)"), o.days.toString(), days.map { it.toString() }) {
                                                limits(o.copy(days = days[it]))
                                            }
                                        }
                                    }
                                    item {
                                        Panel(tr("Device access", "Akses perangkat")) {
                                            Hint(if (exempt) tr("Battery unrestricted", "Baterai tanpa batasan") else tr("Battery optimization on", "Optimasi baterai aktif"))
                                            if (!exempt) Hint(
                                                tr(
                                                    "Select All apps → WA Bot Engine → Don’t optimize.",
                                                    "Pilih Semua aplikasi → WA Bot Engine → Jangan optimalkan."
                                                )
                                            )
                                            OutlinedButton(
                                                ::openBatterySettings,
                                                Modifier.fillMaxWidth().testTag("batterySettings"),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Text(
                                                    if (exempt) tr("Manage battery settings", "Kelola setelan baterai")
                                                    else tr("Disable battery optimization", "Matikan optimasi baterai")
                                                )
                                            }
                                            TextButton({ permissions() }) { Text(tr("Notification access", "Akses notifikasi")) }
                                            TextButton({ erase = true }) {
                                                Text(tr("Erase all data", "Hapus semua data"), color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                    item { AboutPanel() }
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
        if (clearLogs) FeedbackSheet(Feedback.DELETE, tr("Clear all logs?", "Hapus semua log?"),
            tr("This clears all events, reply history and activity counts, including filtered results. Rules and AI memory stay intact.",
                "Semua log, riwayat balasan, dan statistik dihapus, termasuk yang tidak tampil karena filter. Aturan dan memori AI tetap tersimpan."),
            { clearLogs = false }, tr("Delete","Hapus")) {
            clearLogs = false
            lifecycleScope.launch {
                try {
                    vm.db.clearLogs(System.currentTimeMillis())
                    filter = ""
                    clearFailed = false
                } catch (_: android.database.SQLException) { clearFailed = true }
            }
        }
        if (erase) Confirm(tr("Permanently erase all app data?","Hapus permanen semua data aplikasi?"), { erase=false }) {
            getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
        }
    }
}
