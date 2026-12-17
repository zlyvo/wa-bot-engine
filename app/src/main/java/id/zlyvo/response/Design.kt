package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

private val jakarta = FontFamily(
    Font(R.font.jakarta_regular), Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold), Font(R.font.jakarta_bold, FontWeight.Bold))

private val type = Typography().let {
    it.copy(headlineMedium = it.headlineMedium.copy(fontFamily = jakarta, fontSize = 31.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold),
        headlineSmall = it.headlineSmall.copy(fontFamily = jakarta, fontWeight = FontWeight.Bold),
        titleLarge = it.titleLarge.copy(fontFamily = jakarta, fontWeight = FontWeight.Bold),
        titleMedium = it.titleMedium.copy(fontFamily = jakarta, fontWeight = FontWeight.SemiBold),
        bodyLarge = it.bodyLarge.copy(fontFamily = jakarta), bodyMedium = it.bodyMedium.copy(fontFamily = jakarta),
        bodySmall = it.bodySmall.copy(fontFamily = jakarta), labelLarge = it.labelLarge.copy(fontFamily = jakarta),
        labelMedium = it.labelMedium.copy(fontFamily = jakarta), labelSmall = it.labelSmall.copy(fontFamily = jakarta))
}

@Composable
fun AppTheme(o: Options, accent: Accent, content: @Composable () -> Unit) {
    val dark = o.theme == 2 || o.theme == 0 && isSystemInDarkTheme()
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val bars = androidx.core.view.WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightStatusBars = !dark
            bars.isAppearanceLightNavigationBars = !dark
        }
    }
    val ink = if (dark) Color.White else Color(0xFF19191B)
    val paper = if (dark) Color(0xFF242426) else Color(0xFFF4F4F2)
    val bg = if (dark) Color(0xFF101010) else Color(0xFFFFFFFF)
    val line = if (dark) Color(0xFF343437) else Color(0xFFE5E5E2)
    val subtle = if (dark) Color(0xFFBBBBBE) else Color(0xFF606064)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        tertiary = accent.color, onTertiary = Coal,
        primary = ink, onPrimary = bg, primaryContainer = line, onPrimaryContainer = ink,
        secondaryContainer = line, onSecondaryContainer = ink, secondary = ink, onSecondary = bg,
        background = bg, onBackground = ink, surface = paper, onSurface = ink,
        surfaceVariant = line, onSurfaceVariant = subtle, surfaceContainer = paper,
        surfaceContainerHigh = paper, surfaceContainerHighest = line, surfaceContainerLow = paper,
        outline = subtle, outlineVariant = line, surfaceTint = Color.Transparent)
    CompositionLocalProvider(LocalId provides o.indonesian) {
        MaterialTheme(colorScheme = colors, shapes = Shapes(RoundedCornerShape(8.dp),RoundedCornerShape(14.dp),
            RoundedCornerShape(18.dp),RoundedCornerShape(24.dp),RoundedCornerShape(32.dp)), typography = type, content = content)
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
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
