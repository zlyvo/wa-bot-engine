package id.zlyvo.response

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun LaunchScreen(ready: Boolean, finish: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(.9f, tween(580, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(ready, progress.value >= .9f) {
        if (ready && progress.value >= .9f) {
            progress.animateTo(1f, tween(90))
            finish()
        }
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(88.dp).background(Coal,MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center) {
            Glyph(R.drawable.bot_mark, 48, Color.White)
        }
        Spacer(Modifier.height(26.dp))
        Box(Modifier.size(136.dp,4.dp).background(MaterialTheme.colorScheme.outlineVariant,CircleShape)) {
            Box(Modifier.fillMaxWidth(progress.value).fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary,CircleShape))
        }
    }
}

class ServiceSounds(private val context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val on = pool.load(context,R.raw.service_on,1)
    private val off = pool.load(context,R.raw.service_off,1)

    fun play(enabled: Boolean) {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL)
            pool.play(if (enabled) on else off, 1f,1f,1,0,1f)
    }

    fun release() = pool.release()
}
