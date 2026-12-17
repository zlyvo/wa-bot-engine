package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

enum class Feedback { SENDING, SUCCESS, ERROR, DELETE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(kind: Feedback, title: String, detail: String, dismiss: () -> Unit,
                  action: String? = null, onAction: () -> Unit = {}) {
    val palette = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = palette.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start=24.dp,end=24.dp,bottom=24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val color = when(kind) {
                Feedback.SUCCESS -> palette.tertiary
                Feedback.SENDING -> Color(0xFF99D9FF)
                else -> Color(0xFFFFD671)
            }
            Box(Modifier.size(76.dp).background(color, CircleShape),contentAlignment=Alignment.Center) {
                val icon = when(kind) {
                    Feedback.SUCCESS -> R.drawable.line_match
                    Feedback.SENDING -> R.drawable.line_send
                    else -> R.drawable.line_warning
                }
                Glyph(icon, 38, color.foreground())
            }
            Text(title, style = MaterialTheme.typography.headlineSmall,textAlign = TextAlign.Center)
            if (detail.isNotBlank()) Text(detail, style=MaterialTheme.typography.bodyMedium, textAlign=TextAlign.Center,
                color=palette.onSurfaceVariant)
            if (kind == Feedback.SENDING) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top=6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val size = Modifier.weight(1f).heightIn(min=50.dp)
                if (action != null) {
                    FilledTonalButton(dismiss, size) {
                        Text(if (kind == Feedback.DELETE) tr("Cancel","Batal") else tr("Close","Tutup"))
                    }
                    Button(onAction,size, colors = ButtonDefaults.buttonColors(
                        containerColor = if (kind == Feedback.DELETE) palette.error else palette.primary,
                        contentColor = if (kind == Feedback.DELETE) palette.onError else palette.onPrimary)) { Text(action) }
                } else Button(dismiss, size) {
                    Text(if (kind == Feedback.SENDING) tr("Cancel","Batal") else tr("Close","Tutup"))
                }
            }
        }
    }
}

@Composable
fun Confirm(title: String, dismiss: () -> Unit, accept: () -> Unit) {
    FeedbackSheet(Feedback.DELETE,title,tr("This cannot be undone.","Tindakan ini tidak dapat dibatalkan."),
        dismiss,tr("Delete","Hapus"),accept)
}
