package id.zlyvo.response

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

val Coal = Color(0xFF19191B)

@Composable
internal fun BotLogo(size: Int) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size.dp).background(colors.onBackground, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Glyph(R.drawable.bot_mark, size * 56 / 100, colors.background)
    }
}

@Composable
fun Glyph(id: Int, size: Int = 20, color: Color = LocalContentColor.current) {
    Icon(painterResource(id), null, Modifier.size(size.dp), tint = color)
}

@Composable
fun TabBar(tabs: List<String>, current: String, select: (Int) -> Unit) {
    val palette = MaterialTheme.colorScheme
    val icons = listOf(
        R.drawable.line_home,
        R.drawable.line_api,
        R.drawable.line_rules,
        R.drawable.line_logs,
        R.drawable.line_settings
    )
    val indexNow = current.toIntOrNull()?.coerceIn(0, tabs.lastIndex) ?: 0
    val indicatorColor = if (palette.tertiary == palette.background) palette.primary else palette.tertiary
    Column {
        HorizontalDivider(color = palette.outlineVariant)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val slot = maxWidth / tabs.size
            val position by animateDpAsState(slot * (indexNow + 0.5f) - 15.dp, tween(300), label = "tab")
            Box(
                Modifier.offset { IntOffset(position.roundToPx(), 0) }
                    .size(30.dp, 4.dp)
                    .background(indicatorColor, CircleShape)
            )
            Row(Modifier.fillMaxWidth().selectableGroup().padding(top = 6.dp, bottom = 4.dp)) {
                tabs.forEachIndexed { index, label ->
                    val active = indexNow == index
                    val tint = if (active) palette.onSurface else palette.onSurfaceVariant
                    Column(
                        Modifier.weight(1f)
                            .selectable(
                                active,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab
                            ) { if (!active) select(index) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                            Glyph(icons[index], if (active) 23 else 20, tint)
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusDot(running: Boolean, signal: Color) {
    if (!running) {
        Box(Modifier.padding(4.dp).size(8.dp).background(Color(0xFFA6A6AC), CircleShape))
        return
    }
    val pulse = rememberInfiniteTransition(label = "service")
    val phase by pulse.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "pulse"
    )
    Canvas(Modifier.size(16.dp)) {
        drawCircle(signal.copy(alpha = 0.6f * (1 - phase)), (4 + phase * 4).dp.toPx())
        drawCircle(signal, 3.dp.toPx())
    }
}

@Composable
private fun HeroCard(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val glass = LocalGlass.current
    val color = if (glass) Coal.copy(alpha = 0.86f) else Coal
    val border = if (glass) glassEdge() else BorderStroke(1.dp, Color(0xFF333336))
    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = color,
            contentColor = Color.White,
            shape = MaterialTheme.shapes.large,
            border = border,
            content = body
        )
    } else {
        Surface(
            color = color,
            contentColor = Color.White,
            shape = MaterialTheme.shapes.large,
            border = border,
            content = body
        )
    }
}

@Composable
fun ServicePanel(
    o: Options,
    granted: Boolean,
    connected: Boolean,
    queued: Int,
    activate: (Boolean) -> Unit,
    permissions: () -> Unit,
    settings: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.tertiary
    val signal = if (accent.foreground() == Color.White) lerp(accent, Color.White, 0.5f) else accent
    val running = o.active && granted && connected && (o.regular || o.business)
    val status = when {
        !o.active -> tr("Service off", "Layanan nonaktif")
        !granted -> tr("Notification access needed", "Perlu akses notifikasi")
        !connected -> tr("Listener disconnected", "Listener terputus")
        !o.regular && !o.business -> tr("Select a WhatsApp app", "Pilih aplikasi WhatsApp")
        queued > 0 -> tr("Processing messages", "Memproses pesan")
        else -> tr("Service active", "Layanan aktif")
    }
    HeroCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Service", style = MaterialTheme.typography.titleLarge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusDot(running, signal)
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDDDDDE))
                }
            }
            Switch(
                o.active,
                activate,
                Modifier.semantics { contentDescription = "Service" },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = accent,
                    checkedThumbColor = accent.foreground(),
                    checkedBorderColor = accent,
                    uncheckedTrackColor = Color(0xFF535359),
                    uncheckedThumbColor = Color.White,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
        if (!granted || (!o.regular && !o.business) || (o.active && !connected)) {
            if (!granted) {
                Text(
                    tr(
                        "Only WhatsApp and WhatsApp Business notifications are processed.",
                        "Hanya notifikasi WhatsApp dan WhatsApp Business yang diproses."
                    ),
                    color = Color(0xFFDDDDDE),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            val chooseApp = granted && !o.regular && !o.business
            Button(
                if (chooseApp) settings else permissions,
                Modifier.fillMaxWidth().heightIn(min = 46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = accent.foreground()
                )
            ) {
                Text(
                    when {
                        chooseApp -> tr("Select apps", "Pilih aplikasi")
                        granted -> tr("Notification access", "Akses notifikasi")
                        else -> tr("Allow notifications", "Izinkan akses notifikasi")
                    },
                    Modifier.weight(1f)
                )
                Glyph(R.drawable.line_next)
            }
        }
    }
}

@Composable
private fun LiveSparkline(events: List<Event>) {
    var minute by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            minute = System.currentTimeMillis() / 60_000L
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val counts = remember(events, minute) {
        IntArray(15).also { values ->
            for (row in events) {
                val index = minute - row.time / 60_000L
                if (index in 0..14L) values[14 - index.toInt()]++
            }
        }
    }
    val total = counts.sum()
    val peak = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    val muted = Color(0xFFBDBDBD)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Last 15 minutes", "15 menit terakhir"),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = muted
            )
            Text(
                tr(
                    if (total == 1) "1 event" else "${compactCount(total)} events",
                    "${compactCount(total)} aktivitas"
                ),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
        Row(
            Modifier.fillMaxWidth().height(36.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            counts.forEach { n ->
                val fraction = n.toFloat() / peak
                Spacer(
                    Modifier.weight(1f)
                        .height((3 + 33 * fraction).dp)
                        .background(
                            Color.White.copy(if (n == 0) 0.14f else 0.46f + 0.48f * fraction),
                            MaterialTheme.shapes.extraSmall
                        )
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                tr("15 min ago", "15 menit lalu"),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFAAAAAA)
            )
            Text(
                tr("Now", "Sekarang"),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFAAAAAA)
            )
        }
    }
}

@Composable
fun Metrics(
    stats: Map<String, Int>,
    days: Int,
    events: List<Event> = emptyList(),
    open: (String) -> Unit
) {
    val palette = MaterialTheme.colorScheme
    val muted = Color(0xFFBFC0C5)
    val labels = listOf(
        tr("Incoming", "Masuk"),
        tr("Matched", "Cocok"),
        tr("Dispatched", "Diteruskan"),
        tr("API errors", "API gagal")
    )
    val keys = listOf("INCOMING", "MATCH", "DISPATCHED", "API_ERROR")
    val values = keys.map { stats[it] ?: 0 }
    val accentDot = if (palette.tertiary.foreground() == Color.White) {
        lerp(palette.tertiary, Color.White, 0.35f)
    } else palette.tertiary
    val dotColors = listOf(
        Color(0xFF84D6FF),
        accentDot,
        Color(0xFF20B486),
        Color(0xFFFF8A80)
    )
    HeroCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Glyph(R.drawable.line_logs, 20, Color.White)
            Text(tr("Activity", "Aktivitas"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.10f), contentColor = Color.White) {
                Text(
                    "$days " + tr("days", "hari"),
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
        LiveSparkline(events)
        Row(Modifier.fillMaxWidth().height(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (values.sum() == 0) {
                Spacer(
                    Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.12f), MaterialTheme.shapes.small)
                )
            } else {
                values.forEachIndexed { idx, n ->
                    if (n > 0) {
                        Spacer(
                            Modifier.weight(n.toFloat()).fillMaxHeight()
                                .background(dotColors[idx], MaterialTheme.shapes.small)
                        )
                    }
                }
            }
        }
        keys.indices.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { i ->
                    val key = keys[i]
                    val dot = dotColors[i]
                    Surface(
                        onClick = { open(key) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        shape = MaterialTheme.shapes.small,
                        color = dot.copy(alpha = 0.13f),
                        contentColor = Color.White
                    ) {
                        Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Spacer(Modifier.size(7.dp).background(dot, CircleShape))
                                Text(compactCount(values[i]), style = MaterialTheme.typography.titleLarge)
                            }
                            Text(labels[i], style = MaterialTheme.typography.labelSmall, color = muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActionRow(
    icon: Int,
    title: String,
    detail: String,
    active: Boolean = false,
    click: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = click,
        shape = MaterialTheme.shapes.large,
        color = surfaceColor(),
        contentColor = colors.onSurface,
        border = surfaceBorder()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(46.dp).background(
                    if (active) colors.tertiary else colors.surfaceVariant,
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                Glyph(icon, 22, if (active) colors.onTertiary else colors.onSurface)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Glyph(R.drawable.line_next, 18, colors.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyPanel(title: String, detail: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
