package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import android.view.WindowManager

val LocalId = compositionLocalOf { false }
@Composable fun tr(en: String, id: String) = if (LocalId.current) id else en

private val body = FontFamily(
    Font(R.font.space_grotesk_regular), Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold), Font(R.font.space_grotesk_bold, FontWeight.Bold))
private val titles = FontFamily(
    Font(R.font.stack_sans_notch_regular), Font(R.font.stack_sans_notch_medium, FontWeight.Medium),
    Font(R.font.stack_sans_notch_semibold, FontWeight.SemiBold), Font(R.font.stack_sans_notch_bold, FontWeight.Bold))

private val type = Typography().let {
    it.copy(headlineMedium = it.headlineMedium.copy(fontFamily = titles, fontWeight = FontWeight.Bold),
        headlineSmall = it.headlineSmall.copy(fontFamily = titles, fontWeight = FontWeight.Bold),
        titleLarge = it.titleLarge.copy(fontFamily = titles, fontWeight = FontWeight.Bold),
        titleMedium = it.titleMedium.copy(fontFamily = titles, fontWeight = FontWeight.SemiBold),
        bodyLarge = it.bodyLarge.copy(fontFamily = body), bodyMedium = it.bodyMedium.copy(fontFamily = body),
        bodySmall = it.bodySmall.copy(fontFamily = body), labelLarge = it.labelLarge.copy(fontFamily = titles),
        labelMedium = it.labelMedium.copy(fontFamily = titles), labelSmall = it.labelSmall.copy(fontFamily = titles))
}

@Composable
fun AppTheme(o: Options, content: @Composable () -> Unit) {
    val dark = o.theme == 2 || o.theme == 0 && isSystemInDarkTheme()
    val ink = if (dark) Color.White else Color(0xFF212529)
    val paper = if (dark) Color(0xFF1C1C1E) else Color.White
    val bg = if (dark) Color(0xFF101010) else Color(0xFFF0F2F5)
    val line = if (dark) Color(0xFF343437) else Color(0xFFDEE2E6)
    val subtle = if (dark) Color(0xFFBBBBBE) else Color(0xFF59616A)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = bg, primaryContainer = line, onPrimaryContainer = ink,
        secondaryContainer = line, onSecondaryContainer = ink, secondary = ink, onSecondary = bg,
        background = bg, onBackground = ink, surface = paper, onSurface = ink,
        surfaceVariant = line, onSurfaceVariant = subtle, surfaceContainer = paper,
        surfaceContainerHigh = paper, surfaceContainerHighest = line, surfaceContainerLow = paper,
        outline = subtle, outlineVariant = line, surfaceTint = Color.Transparent)
    CompositionLocalProvider(LocalId provides o.indonesian) {
        MaterialTheme(colorScheme = colors, shapes = Shapes(RoundedCornerShape(4.dp),RoundedCornerShape(6.dp),
            RoundedCornerShape(8.dp),RoundedCornerShape(10.dp),RoundedCornerShape(14.dp)), typography = type, content = content)
    }
}

@Composable fun Modifier.grid(): Modifier {
    val dot = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)
    return drawBehind {
        val space = 18.dp.toPx()
        var y = space/2
        while (y < size.height) {
            var x = space/2
            while (x < size.width) {
                drawCircle(dot, 0.85.dp.toPx(), Offset(x,y))
                x += space
            }
            y += space
        }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable fun Heading(title: String) = Text(title, style = MaterialTheme.typography.titleMedium)
@Composable fun Hint(message: String) = Text(message, style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun FullEditor(close: () -> Unit, title: String, save: (() -> Unit)?, enabled: Boolean = true,
               content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = close)
    val window = generateSequence(LocalView.current.context) { (it as? android.content.ContextWrapper)?.baseContext }
        .filterIsInstance<android.app.Activity>().first().window
    DisposableEffect(window) {
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        val wasSecure = window.attributes.flags and secure != 0
        window.addFlags(secure)
        onDispose { if (!wasSecure) window.clearFlags(secure) }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("editor")) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TextButton(close) { Text(tr("Close","Tutup")) }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (save != null) Button(save, enabled = enabled) { Text(tr("Save","Simpan")) }
            }
            HorizontalDivider()
            content()
        }
    }
}
