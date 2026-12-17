package id.zlyvo.response

import android.content.ActivityNotFoundException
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

@Composable
fun AccentPicker(selected: Accent, select: (Accent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Accent color","Warna aksen"), Modifier.weight(1f))
        Hint(tr(selected.en,selected.id))
    }
    Column(Modifier.selectableGroup()) {
        Accent.entries.chunked(4).forEach { row ->
            Row {
                row.forEach { accent ->
                    val name = tr(accent.en,accent.id)
                    val active = selected == accent
                    Box(Modifier.weight(1f).height(50.dp).semantics { contentDescription = name }
                        .selectable(active,role = Role.RadioButton) { select(accent) },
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
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = Coal)) {
            Text("neoxr.eu", Modifier.weight(1f))
            Glyph(R.drawable.line_next)
        }
        if (failed) Hint(tr("Open https://neoxr.eu in a browser.","Buka https://neoxr.eu di browser."))
    }
}
