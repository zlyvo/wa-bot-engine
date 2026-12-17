package id.zlyvo.response

import android.content.ActivityNotFoundException
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

enum class Accent(val color: Color, val en: String, val id: String) {
    LIME(Color(0xFFB8F45B), "Lime", "Limau"),
    MINT(Color(0xFF6BE9BD), "Mint", "Mint"),
    SKY(Color(0xFF84D6FF), "Sky blue", "Biru langit"),
    LAVENDER(Color(0xFFC4ABFF), "Lavender", "Lavendel"),
    ROSE(Color(0xFFFFA6CC), "Rose", "Merah muda"),
    CORAL(Color(0xFFFF9682), "Coral", "Koral"),
    PEACH(Color(0xFFFFBF78), "Peach", "Persik"),
    GOLD(Color(0xFFFFDA60), "Gold", "Emas")
}

private val hexPattern = Regex("#[0-9a-fA-F]{6}")
private fun Color.hex() = "#%06X".format(toArgb() and 0xFFFFFF)
fun Color.foreground() = if (luminance() > .18f) Color.Black else Color.White

fun resolveAccent(value: String?): Color {
    val preset = Accent.entries.firstOrNull { it.name == value }
    if (preset != null) return preset.color
    return if (value != null && hexPattern.matches(value))
        Color(0xFF000000L or value.drop(1).toLong(16)) else Accent.LIME.color
}

@Composable
fun AccentPicker(selected: String?, select: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val current = resolveAccent(selected)
    val preset = Accent.entries.firstOrNull { it.color == current }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Accent color","Warna aksen"), Modifier.weight(1f))
        Hint(preset?.let { tr(it.en,it.id) } ?: current.hex())
    }
    Column(Modifier.selectableGroup()) {
        Accent.entries.chunked(4).forEach { row ->
            Row {
                row.forEach { accent ->
                    val name = tr(accent.en,accent.id)
                    val active = preset == accent
                    Box(Modifier.weight(1f).height(50.dp).semantics { contentDescription = name }
                        .selectable(active, interactionSource = remember { MutableInteractionSource() },
                            indication = null, role = Role.RadioButton) { select(accent.name) },
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(44.dp)
                            .then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .padding(4.dp).background(accent.color, CircleShape), contentAlignment = Alignment.Center) {
                            if (active) Glyph(R.drawable.line_match, 21, Coal)
                        }
                    }
                }
            }
        }
    }
    OutlinedButton({ editing = true }, Modifier.fillMaxWidth().heightIn(min=48.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Box(Modifier.size(20.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant,CircleShape).background(current,CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(tr("Custom color","Warna kustom"))
    }
    if (editing) ColorEditor(current, { editing = false }) { select(it); editing = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorEditor(initial: Color, close: () -> Unit, apply: (String) -> Unit) {
    var hex by rememberSaveable { mutableStateOf(initial.hex()) }
    val valid = hexPattern.matches(hex)
    val color = if (valid) resolveAccent(hex) else initial
    ModalBottomSheet(onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Heading(tr("Custom color","Warna kustom"))
            Surface(color = color, contentColor = color.foreground(), shape = MaterialTheme.shapes.medium) {
                Text(color.hex(), Modifier.fillMaxWidth().padding(18.dp),style=MaterialTheme.typography.titleLarge)
            }
            Field("HEX (#RRGGBB)",hex) {
                val digits = it.trim().removePrefix("#")
                if (digits.length <= 6 && digits.all { ch -> ch.digitToIntOrNull(16) != null })
                    hex = "#" + digits.uppercase()
            }
            if (!valid) Hint(tr("Enter six hex digits.","Masukkan enam digit heksadesimal."))
            val channels = listOf(tr("Red","Merah"),tr("Green","Hijau"),tr("Blue","Biru"))
            channels.forEachIndexed { index, label ->
                val shift = 16 - index * 8
                val rgb = color.toArgb()
                val channel = (rgb shr shift) and 255
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f))
                    Text(channel.toString())
                }
                Slider(channel.toFloat(), { next ->
                    hex = Color((rgb and (255 shl shift).inv()) or (next.roundToInt() shl shift)).hex()
                }, Modifier.semantics { contentDescription = label }, valueRange = 0f..255f)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(close,Modifier.weight(1f)) { Text(tr("Cancel","Batal")) }
                Button({ apply(hex) },Modifier.weight(1f),enabled = valid) { Text(tr("Apply","Terapkan")) }
            }
        }
    }
}

@Composable
fun AboutPanel() {
    val handler = LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    Panel {
        Heading(tr("About","Tentang"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(46.dp).background(Coal, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                Glyph(R.drawable.bot_mark, 28, Color.White)
            }
            Column {
                Heading("WA Bot Engine")
                Hint(tr("Version","Versi") + " " + BuildConfig.VERSION_NAME)
            }
        }
        Text(tr("Created by Neoxr Creative with help from Codex.",
            "Dibuat oleh Neoxr Creative dengan bantuan Codex."), style = MaterialTheme.typography.bodyMedium)
        Button({
            failed = try {
                handler.openUri("https://neoxr.eu")
                false
            } catch (_: IllegalArgumentException) { true }
            catch (_: ActivityNotFoundException) { true }
        }, Modifier.fillMaxWidth().heightIn(min=48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary)) {
            Text("neoxr.eu", Modifier.weight(1f))
            Glyph(R.drawable.line_next)
        }
        if (failed) Hint(tr("Open https://neoxr.eu in a browser.","Buka https://neoxr.eu di browser."))
    }
}

@Composable
fun WatermarkPanel() {
    val context = LocalContext.current
    val prefs by remember(context) { context.watermark }.collectAsState(Watermark())
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(prefs.text) { mutableStateOf(prefs.text) }
    Panel {
        Toggle(tr("Reply watermark","Watermark balasan"), prefs.enabled) {
            scope.launch { context.enableWatermark(it) }
        }
        if (prefs.enabled) {
            Field(tr("Watermark text","Teks watermark"),text) {
                if (it.length <= 160) text = it.replace('\n',' ').replace('\r',' ')
            }
            Hint(tr("Preview","Pratinjau") + "\n" + Watermark(text = text).line)
            Button({ scope.launch { context.saveWatermark(text) } },
                enabled = text.isNotBlank() && text.trim() != prefs.text) {
                Text(tr("Save watermark","Simpan watermark"))
            }
        }
    }
}
