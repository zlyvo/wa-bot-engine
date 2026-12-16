package id.zlyvo.response

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
    private var granted by mutableStateOf(false)
    private val vm by viewModels<BotViewModel>()
    private val api by viewModels<ApiViewModel>()

    override fun onResume() {
        super.onResume()
        granted = packageName in NotificationManagerCompat.getEnabledListenerPackages(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val config by vm.settings.collectAsState(Options())
            val profiles by api.profiles.collectAsState()
            val names = profiles.associate { it.id to it.name }
            val rules by vm.rules.collectAsState(emptyList())
            val history by vm.history.collectAsState(emptyList())
            val events by vm.events.collectAsState(emptyList())
            val totals by vm.counts.collectAsState(emptyList())
            val connected by Live.connected.collectAsState()
            val queued by Live.queued.collectAsState()
            var filter by rememberSaveable { mutableStateOf("") }
            val dark = config.theme == 2 || config.theme == 0 && isSystemInDarkTheme()
            val colors = if (dark) darkColorScheme(
                primary = Color(0xFF79DFBE), onPrimary = Color(0xFF00382C),
                primaryContainer = Color(0xFF005141), onPrimaryContainer = Color(0xFFADFFDF),
                background = Color(0xFF101916), surface = Color(0xFF17221F)
            ) else lightColorScheme(
                primary = Color(0xFF006B55), primaryContainer = Color(0xFFABF5D9),
                onPrimaryContainer = Color(0xFF00382B), background = Color(0xFFF2F6F4),
                surface = Color.White
            )
            MaterialTheme(colorScheme = colors) {
                val nav = rememberNavController()
                val pages = listOf("Beranda", "API", "Aturan", "Log", "Setelan")
                val entry by nav.currentBackStackEntryAsState()
                val page = entry?.destination?.route ?: pages.first()
                var erase by remember { mutableStateOf(false) }
                var editing by remember { mutableStateOf<Rule?>(null) }
                var deleting by remember { mutableStateOf<Rule?>(null) }
                Scaffold(
                    bottomBar = {
                        NavigationBar(containerColor = colors.surface) {
                            pages.forEachIndexed { index, label ->
                                NavigationBarItem(page == label, { nav.navigate(label) {
                                    popUpTo(pages.first()) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                } }, {
                                    Icon(listOf(Icons.Default.Home, Icons.Default.Build, Icons.AutoMirrored.Filled.List, Icons.Default.DateRange,
                                        Icons.Default.Settings)[index], null)
                                }, label = { Text(label) }, colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = colors.primaryContainer,
                                    selectedIconColor = colors.onPrimaryContainer))
                            }
                        }
                    },
                    floatingActionButton = {
                        if (page == "Aturan") ExtendedFloatingActionButton(
                            text = { Text("Tambah aturan") },
                            icon = { Icon(Icons.Default.Add, null) },
                            onClick = { editing = Rule(keyword = "", reply = "") },
                            containerColor = colors.primary, contentColor = colors.onPrimary
                        )
                    }
                ) { padding ->
                    NavHost(nav, pages.first(), Modifier.padding(padding)) {
                        pages.forEach { route -> composable(route) {
                    LazyColumn(Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Text(if (route == "Beranda") "WA Bot Engine" else route,
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        when (route) {
                            "Beranda" -> {
                                item {
                                    Surface(shape = RoundedCornerShape(24.dp), color = colors.primaryContainer) {
                                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(if (config.active && granted) "Balasan aktif" else "Balasan nonaktif",
                                                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                                                Switch(config.active && granted, vm::activate,
                                                    enabled = granted)
                                            }
                                            Text(if (connected) "Listener terhubung · $queued antre" else "Listener belum terhubung")
                                            Text("Aksesibilitas tidak digunakan untuk teks")
                                            if (!granted) {
                                                Spacer(Modifier.height(12.dp))
                                                Text("Android memberi akses ke semua notifikasi. Aplikasi ini hanya memproses WhatsApp dan WhatsApp Business di HP ini.")
                                                Button({ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                                                    Text("Buka akses notifikasi")
                                                }
                                            } else Text("Jeda ${config.seconds} detik per chat")
                                        }
                                    }
                                }
                                item { Panel {
                                    Text("Ringkasan", fontWeight = FontWeight.Bold)
                                    Text("Aturan aktif · ${rules.count { it.enabled }}")
                                    Text("API aktif · ${profiles.count { it.enabled }}")
                                    val stats = totals.associate { it.status to it.total }
                                    Text("Dalam ${config.days} hari terakhir")
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        listOf("Masuk" to "INCOMING", "Cocok" to "MATCH", "Diteruskan" to "DISPATCHED", "Gagal" to "API_ERROR").forEach { (title, key) ->
                                            Column {
                                                Text((stats[key] ?: 0).toString(), style = MaterialTheme.typography.headlineMedium, color = colors.primary)
                                                Text(title, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                    events.firstOrNull()?.let { Text("Terbaru · ${it.status}  ${it.command}") }
                                    OutlinedButton({ nav.navigate("Aturan") }) { Text("Kelola aturan") }
                                } }
                            }
                            "API" -> apiList(profiles, api, rules) { editing = it }
                            "Aturan" -> {
                                item { Text("Aturan aktif  ${rules.count { it.enabled }} / ${rules.size}",
                                    style = MaterialTheme.typography.titleMedium) }
                                if (rules.isEmpty()) item {
                                    Panel {
                                        Text("Mulai dengan satu kata kunci", fontWeight = FontWeight.Bold)
                                        Text("Misalnya, balas “halo” dengan “Halo kak, ada yang bisa kami bantu?”")
                                    }
                                }
                                items(rules, key = { it.id }) { rule ->
                                    Panel {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${rule.mode.label} · ${rule.keyword} · P${rule.priority}",
                                                    style = MaterialTheme.typography.labelSmall, color = colors.primary)
                                                Text(rule.name.ifBlank { rule.keyword }, style = MaterialTheme.typography.titleLarge,
                                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                            Switch(rule.enabled, { vm.save(rule.copy(enabled = it)) })
                                        }
                                        Text(if (rule.api.isEmpty()) rule.reply else "API · " + (names[rule.api] ?: "Tidak tersedia"), maxLines = 4, overflow = TextOverflow.Ellipsis)
                                        Row {
                                            TextButton({ editing = rule }) { Text("Edit") }
                                            TextButton({ deleting = rule }) { Text("Hapus", color = colors.error) }
                                        }
                                    }
                                }
                            }
                            "Log" -> {
                                item { Field("Cari status, perintah, tanggal atau API", filter) { filter = it } }
                                val display = events.map { event ->
                                    val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(event.time))
                                    "$time · ${event.status}  ${event.command} ${names[event.api].orEmpty()} " +
                                        (if (event.duration > 0) " · ${event.duration} ms" else "")
                                }.filter { it.contains(filter, true) }
                                if (display.isEmpty()) item { Panel { Text("Tidak ada aktivitas yang cocok.") } }
                                items(display) { line -> Panel { Text(line) } }
                                item { Text("Riwayat balasan · status diteruskan tidak menjamin penerimaan.") }
                                if (history.isEmpty()) item { Panel { Text("Belum ada balasan.") } }
                                items(history, key = { it.fingerprint }) {
                                    Panel {
                                        Text(if (it.business) "WhatsApp Business" else "WhatsApp", color = colors.primary)
                                        Text(it.keyword, fontWeight = FontWeight.Bold)
                                        val date = SimpleDateFormat("dd MMM, HH:mm:ss", Locale.getDefault()).format(Date(it.time))
                                        Text("$date · " + if (it.sent) "Diteruskan" else "Gagal")
                                    }
                                }
                            }
                            else -> item {
                                val power = getSystemService(android.os.PowerManager::class.java)
                                Panel {
                                    Toggle("Bot aktif", config.active, vm::activate)
                                    Text("Matikan bot untuk membatalkan antrean dan permintaan otomatis. Fetch manual terpisah.")
                                    TextButton({ erase = true }) { Text("Hapus semua data lokal", color = colors.error) }
                                    Text(if (power.isIgnoringBatteryOptimizations(packageName)) "Baterai tanpa batasan" else "Optimasi baterai aktif")
                                    fun update(o: Options) { lifecycleScope.launch { applyLimits(o) } }
                                    Toggle("WhatsApp", config.regular) { update(config.copy(regular = it)) }
                                    Toggle("WhatsApp Business", config.business) { update(config.copy(business = it)) }
                                    Pick("Paralel", config.parallel.toString(), (1..5).map { it.toString() }) { update(config.copy(parallel = it + 1)) }
                                    val days = listOf(1, 3, 7, 14, 30)
                                    Pick("Retensi log", "${config.days} hari", days.map { "$it hari" }) { update(config.copy(days = days[it])) }
                                    TextButton({ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("Akses notifikasi") }
                                }
                                Spacer(Modifier.height(12.dp))
                                Preferences(config, { lifecycleScope.launch { setDelay(it) } },
                                    { lifecycleScope.launch { saveTheme(it) } })
                            }
                        }
                    }
                        } }
                    }
                }
                if (erase) AlertDialog(onDismissRequest = { erase = false },
                    title = { Text("Hapus semua data?") },
                    text = { Text("Profil, kredensial, aturan, setelan dan riwayat akan dihapus permanen. Aplikasi akan ditutup.") },
                    confirmButton = { TextButton({
                        getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
                    }) { Text("Hapus permanen") } },
                    dismissButton = { TextButton({ erase = false }) { Text("Batal") } })
                api.draft?.let { ApiEditor(api, it) }
                editing?.let { rule ->
                    RuleEditor(rule, names, { editing = null }) {
                        vm.save(it)
                        editing = null
                    }
                }
                deleting?.let { rule ->
                    AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Hapus aturan?") },
                        text = { Text(rule.keyword) }, confirmButton = {
                            TextButton({ vm.delete(rule); deleting = null }) { Text("Hapus") }
                        }, dismissButton = { TextButton({ deleting = null }) { Text("Batal") } })
                }
            }
        }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content)
    }
}

@Composable
private fun Preferences(config: Options, save: (Int) -> Unit, choose: (Int) -> Unit) {
    var seconds by rememberSaveable(config.seconds) { mutableStateOf(config.seconds.toString()) }
    val value = seconds.toIntOrNull()?.takeIf { it in 1..86400 }
    Panel {
        Text("Jeda per percakapan", style = MaterialTheme.typography.titleMedium)
        Text("Jeda berlaku untuk seluruh anggota dalam satu grup. Pesan selama jeda dilewati.")
        OutlinedTextField(seconds, { if (it.length <= 5 && it.all(Char::isDigit)) seconds = it },
            label = { Text("Detik (1–86400)") }, isError = value == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
        Button({ value?.let(save) }, enabled = value != null && value != config.seconds) { Text("Simpan jeda") }
        HorizontalDivider()
        Text("Tampilan", style = MaterialTheme.typography.titleMedium)
        listOf("Ikuti sistem", "Terang", "Gelap").forEachIndexed { index, label ->
            Row(Modifier.fillMaxWidth().clickable { choose(index) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(config.theme == index, { choose(index) })
                Text(label)
            }
        }
        HorizontalDivider()
        Text("Prioritas tinggi diperiksa dahulu. Hanya aturan pertama yang cocok yang dipakai.")
    }
}

