package id.zlyvo.response

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LocalId = compositionLocalOf { false }
@Composable fun tr(en: String, id: String) = if (LocalId.current) id else en

private val jakarta = FontFamily(
    Font(R.font.jakarta_regular),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold)
)

private fun appTypography(family: FontFamily) = Typography().let {
    it.copy(
        displayLarge = it.displayLarge.copy(fontFamily = family),
        displayMedium = it.displayMedium.copy(fontFamily = family),
        displaySmall = it.displaySmall.copy(fontFamily = family),
        headlineLarge = it.headlineLarge.copy(fontFamily = family),
        headlineMedium = it.headlineMedium.copy(
            fontFamily = family,
            fontSize = 31.sp,
            letterSpacing = (-1).sp,
            fontWeight = FontWeight.Bold
        ),
        headlineSmall = it.headlineSmall.copy(fontFamily = family, fontWeight = FontWeight.Bold),
        titleLarge = it.titleLarge.copy(fontFamily = family, fontWeight = FontWeight.Bold),
        titleMedium = it.titleMedium.copy(fontFamily = family, fontWeight = FontWeight.SemiBold),
        titleSmall = it.titleSmall.copy(fontFamily = family),
        bodyLarge = it.bodyLarge.copy(fontFamily = family),
        bodyMedium = it.bodyMedium.copy(fontFamily = family),
        bodySmall = it.bodySmall.copy(fontFamily = family),
        labelLarge = it.labelLarge.copy(fontFamily = family),
        labelMedium = it.labelMedium.copy(fontFamily = family),
        labelSmall = it.labelSmall.copy(fontFamily = family)
    )
}

private val appType = appTypography(jakarta)
private val systemType = appTypography(FontFamily.Default)

internal data class ResolvedTheme(val id: String, val dark: Boolean, val blur: Boolean)

// Keep compatibility with legacy "glass" or integer values mapped before split blur variants.
internal fun resolveTheme(mode: String, systemDark: Boolean): ResolvedTheme {
    val id = when (mode) {
        "glass" -> if (systemDark) "dark_blur" else "light_blur"
        "light", "dark", "amoled", "dark_blur", "light_blur" -> mode
        else -> "system"
    }
    val dark = when (id) {
        "system" -> systemDark
        "light", "light_blur" -> false
        else -> true
    }
    return ResolvedTheme(id, dark, id == "dark_blur" || id == "light_blur")
}

// Android 15 can keep the system button tint when only the app palette changes.
@Composable
internal fun navigationSurface(background: Color): Color = when {
    android.os.Build.VERSION.SDK_INT < 35 -> background
    isSystemInDarkTheme() -> Color(0xFF141416)
    else -> Color(0xFFF2F2F4)
}

@Composable
internal fun SystemBarColors(background: Color) {
    val view = LocalView.current
    val dialog = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    val window = dialog ?: generateSequence(view.context) {
        (it as? android.content.ContextWrapper)?.baseContext
    }.filterIsInstance<android.app.Activity>().firstOrNull()?.window ?: return
    val light = background.luminance() > 0.5f
    val navigation = navigationSurface(background)
    DisposableEffect(window, background, navigation) {
        val decor = window.decorView
        fun applyAppearance() {
            @Suppress("DEPRECATION")
            window.navigationBarColor = navigation.toArgb()
            if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = true
            val bars = androidx.core.view.WindowCompat.getInsetsController(window, decor)
            bars.isAppearanceLightStatusBars = light
            bars.isAppearanceLightNavigationBars = navigation.luminance() > 0.5f
        }
        val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) applyAppearance()
        }
        val update = Runnable { applyAppearance() }
        applyAppearance()
        decor.postOnAnimation(update)
        decor.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            decor.removeCallbacks(update)
            if (decor.viewTreeObserver.isAlive) {
                decor.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
            }
        }
    }
}

@Composable
fun AppTheme(o: Options, accent: Color, content: @Composable () -> Unit) {
    val theme = resolveTheme(o.themeMode, isSystemInDarkTheme())
    val dark = theme.dark
    val amoled = theme.id == "amoled"
    val ink = if (dark) Color.White else Color(0xFF19191B)
    val paper = if (dark) Color(0xFF242426) else Color(0xFFF4F4F2)
    val bg = if (dark) Color(0xFF101010) else Color(0xFFFFFFFF)
    val line = if (dark) Color(0xFF343437) else Color(0xFFE5E5E2)
    val subtle = if (dark) Color(0xFFBBBBBE) else Color(0xFF606064)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        tertiary = accent,
        onTertiary = accent.foreground(),
        primary = ink,
        onPrimary = bg,
        primaryContainer = line,
        onPrimaryContainer = ink,
        secondaryContainer = line,
        onSecondaryContainer = ink,
        secondary = ink,
        onSecondary = bg,
        background = bg,
        onBackground = ink,
        surface = paper,
        onSurface = ink,
        surfaceVariant = line,
        onSurfaceVariant = subtle,
        surfaceContainer = paper,
        surfaceContainerHigh = paper,
        surfaceContainerHighest = line,
        surfaceContainerLow = paper,
        outline = line,
        outlineVariant = line,
        surfaceTint = Color.Transparent
    )
    val radius = when (o.cardShape) {
        "square" -> 4
        "round" -> 24
        else -> 14
    }
    val density = LocalDensity.current
    val scaledDensity = remember(density, o.textScale) {
        Density(density.density, density.fontScale * o.textScale.coerceIn(80, 140) / 100f)
    }
    val scheme = if (amoled) colors.copy(background = Color.Black, surface = Color(0xFF111111),
        surfaceContainer = Color(0xFF111111), surfaceContainerHigh = Color(0xFF111111),
        surfaceContainerLow = Color(0xFF111111)) else colors
    SystemBarColors(if (amoled) Color.Black else bg)
    CompositionLocalProvider(
        LocalId provides o.indonesian,
        LocalGlass provides theme.blur,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(
                RoundedCornerShape(8.dp),
                RoundedCornerShape(14.dp),
                RoundedCornerShape(18.dp),
                RoundedCornerShape(radius.dp),
                RoundedCornerShape((radius + 6).dp)
            ),
            typography = if (o.systemFont) systemType else appType,
            content = content
        )
    }
}

@Composable
fun Panel(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = surfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = surfaceBorder()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable fun Heading(title: String) = Text(title, style = MaterialTheme.typography.titleMedium)
@Composable fun Hint(message: String) = Text(
    message,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun FullEditor(
    close: () -> Unit,
    title: String,
    save: (() -> Unit)?,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (LocalGlass.current) GlassBackground()
        Surface(
            Modifier.fillMaxSize(),
            color = if (LocalGlass.current) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("editor")) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    TextButton(close) { Text(tr("Close", "Tutup")) }
                    Text(
                        title,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (save != null) Button(save, enabled = enabled) { Text(tr("Save", "Simpan")) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                content()
            }
        }
    }
}
