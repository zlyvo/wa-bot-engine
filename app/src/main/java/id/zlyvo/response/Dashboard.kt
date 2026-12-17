package id.zlyvo.response

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val Coal = Color(0xFF19191B)

@Composable
fun Glyph(id: Int, size: Int = 20, color: Color = LocalContentColor.current) {
    Icon(painterResource(id), null, Modifier.size(size.dp), tint = color)
}

@Composable
fun TabBar(tabs: List<String>, current: String, select: (Int) -> Unit) {
    val palette = MaterialTheme.colorScheme
    val icons = listOf(R.drawable.line_home, R.drawable.line_api, R.drawable.line_rules,
        R.drawable.line_logs, R.drawable.line_settings)
    Column {
        HorizontalDivider(color = palette.outlineVariant)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val slot = maxWidth / tabs.size
            val position by animateDpAsState(slot * (current.toInt() + .5f) - 15.dp, tween(300),label = "tab")
            Box(Modifier.offset(x = position).size(30.dp,4.dp).background(palette.tertiary, CircleShape))
            Row(Modifier.fillMaxWidth().selectableGroup().padding(top=6.dp,bottom=4.dp)) {
                tabs.forEachIndexed { index, label ->
                    val active = current == index.toString()
                    val tint = if (active) palette.onSurface else palette.onSurfaceVariant
                    Column(Modifier.weight(1f).selectable(active,
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                        role = Role.Tab) { if (!active) select(index) }.padding(vertical=4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(30.dp),contentAlignment=Alignment.Center) {
                            Glyph(icons[index],if (active) 23 else 20,tint)
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.Bold else null,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint)
                    }
                }
            }
        }
    }
}

@Composable
fun ServicePanel(o: Options, granted: Boolean, connected: Boolean, queued: Int, activate: (Boolean) -> Unit,
                 permissions: () -> Unit, settings: () -> Unit) {
    val accent = MaterialTheme.colorScheme.tertiary
    val signal = if (accent.foreground() == Color.White) androidx.compose.ui.graphics.lerp(accent, Color.White, .5f) else accent
    val running = o.active && granted && connected && (o.regular || o.business)
    val status = when {
        !o.active -> tr("Service off","Layanan nonaktif")
        !granted -> tr("Notification access needed","Perlu akses notifikasi")
        !connected -> tr("Listener disconnected","Listener terputus")
        !o.regular && !o.business -> tr("Select a WhatsApp app","Pilih aplikasi WhatsApp")
        queued > 0 -> tr("Processing messages","Memproses pesan")
        else -> tr("Service active","Layanan aktif")
    }
    Surface(color = Coal, contentColor = Color.White, shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp,Color(0xFF333336))) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Service", style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (running) {
                            val pulse = rememberInfiniteTransition(label = "service")
                            val phase by pulse.animateFloat(0f,1f,infiniteRepeatable(tween(1500, easing = LinearEasing)),label="pulse")
                            Canvas(Modifier.size(16.dp)) {
                                drawCircle(signal.copy(alpha = 0.6f * (1-phase)), (4 + phase * 4).dp.toPx())
                                drawCircle(signal, 3.dp.toPx())
                            }
                        } else Box(Modifier.padding(3.dp).size(8.dp).background(Color(0xFFA6A6AC),CircleShape))
                        Text(status, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDDDDDE))
                    }
                }
                Switch(o.active, activate, Modifier.semantics { contentDescription = "Service" }, colors = SwitchDefaults.colors(checkedTrackColor = accent,
                    checkedThumbColor = accent.foreground(), uncheckedTrackColor = Color(0xFF535359),
                    uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
            }
            if (!granted || (!o.regular && !o.business) || (o.active && !connected)) {
                Spacer(Modifier.height(12.dp))
                if (!granted) {
                    Text(tr("Only WhatsApp and WhatsApp Business notifications are processed.",
                        "Hanya notifikasi WhatsApp dan WhatsApp Business yang diproses."),
                        color = Color(0xFFDDDDDE), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                }
                val chooseApp = granted && !o.regular && !o.business
                Button(if (chooseApp) settings else permissions, Modifier.fillMaxWidth().heightIn(min=46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accent.foreground())) {
                    Text(when {
                        chooseApp -> tr("Select apps","Pilih aplikasi")
                        granted -> tr("Notification access","Akses notifikasi")
                        else -> tr("Allow notifications","Izinkan akses notifikasi")
                    }, Modifier.weight(1f))
                    Glyph(R.drawable.line_next)
                }
            }
        }
    }
}

@Composable
fun Metrics(stats: Map<String, Int>, days: Int, open: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Activity","Aktivitas"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Hint("$days " + tr("days","hari"))
    }
    val labels = listOf(tr("Incoming","Masuk"), tr("Matched","Cocok"),
        tr("Dispatched","Diteruskan"),tr("API errors","API gagal"))
    val keys = listOf("INCOMING","MATCH","DISPATCHED","API_ERROR")
    val icons = listOf(R.drawable.line_inbox,R.drawable.line_match,R.drawable.line_send,R.drawable.line_warning)
    keys.indices.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { i ->
                val key = keys[i]
                val palette = MaterialTheme.colorScheme
                Surface(onClick = { open(key) }, modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = MaterialTheme.shapes.medium,
                    color = if (i == 0) palette.primary else palette.surface,
                    contentColor = if (i == 0) palette.onPrimary else palette.onSurface) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.size(26.dp).background(if (i == 0) palette.tertiary else palette.background,
                                MaterialTheme.shapes.extraSmall), contentAlignment = Alignment.Center) {
                                Glyph(icons[i],16,if(i == 0) palette.onTertiary else palette.onSurface)
                            }
                            Text(labels[i], style = MaterialTheme.typography.labelLarge)
                        }
                        Text((stats[key] ?: 0).toString(), style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun ActionRow(icon: Int, title: String, detail: String, click: () -> Unit) {
    Surface(onClick = click, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.background,CircleShape),contentAlignment=Alignment.Center) {
                Glyph(icon)
            }
            Column(Modifier.weight(1f)) {
                Heading(title)
                if (detail.isNotBlank()) Hint(detail)
            }
            Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape),contentAlignment=Alignment.Center) {
                Glyph(R.drawable.line_next,17, MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
fun EmptyPanel(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical=24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title,style = MaterialTheme.typography.titleLarge)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
