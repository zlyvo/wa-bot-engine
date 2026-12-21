package id.zlyvo.response

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

@Composable
fun ApiPriority(vm: ApiViewModel, settings: AiSettings) {
    val profiles = settings.profiles
    var instruction by remember(settings.systemInstruction) { mutableStateOf(settings.systemInstruction) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button({ vm.start() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(tr("Add API","Tambah API"))
        }
        Hint(tr("Tap a model to edit. Drag ≡ to set priority. Disabled APIs are skipped. If an API fails, the next one receives the same prompt and any enabled memory.",
            "Ketuk model untuk mengedit. Geser ≡ untuk mengatur prioritas. API nonaktif dilewati. Jika gagal, API berikutnya menerima pesan dan memori yang aktif."))
        var dragging by remember(profiles) { mutableIntStateOf(-1) }
        var offset by remember { mutableFloatStateOf(0f) }
        var step by remember { mutableIntStateOf(1) }
        val target = if (dragging < 0) -1 else (dragging + (offset / step).roundToInt()).coerceIn(profiles.indices)
        val handle = tr("Drag to reorder","Geser untuk mengurutkan")
        val up = tr("Move up","Naik")
        val down = tr("Move down","Turun")
        Column {
            profiles.forEachIndexed { i, profile ->
                val shift = when {
                    dragging == i -> offset
                    i > dragging && i <= target -> -step.toFloat()
                    i < dragging && i >= target -> step.toFloat()
                    else -> 0f
                }
                Surface(
                    Modifier.fillMaxWidth().onSizeChanged { step = it.height.coerceAtLeast(1) }
                        .zIndex(if (dragging == i) 1f else 0f).graphicsLayer { translationY = shift }
                        .padding(vertical = 4.dp),
                    shape = MaterialTheme.shapes.large,
                    color = surfaceColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = surfaceBorder(),
                    tonalElevation = if (dragging == i) 8.dp else 0.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "≡",
                            Modifier.testTag("handle$i").semantics {
                                contentDescription = handle
                                customActions = buildList {
                                    if (i > 0) add(CustomAccessibilityAction(up) { vm.move(i, i - 1); true })
                                    if (i < profiles.lastIndex) add(CustomAccessibilityAction(down) { vm.move(i, i + 1); true })
                                }
                            }.pointerInput(profiles, vm.busy) {
                                if (!vm.busy) detectDragGestures(
                                    onDragStart = { dragging = i; offset = 0f },
                                    onDragCancel = { dragging = -1 },
                                    onDragEnd = {
                                        val to = (i + (offset / step).roundToInt()).coerceIn(profiles.indices)
                                        dragging = -1
                                        vm.move(i, to)
                                    }
                                ) { change, delta -> change.consume(); offset += delta.y }
                            }.padding(horizontal = 16.dp, vertical = 14.dp),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Box(
                            Modifier.size(28.dp).background(
                                if (profile.enabled && profile.valid) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                androidx.compose.foundation.shape.CircleShape
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${i + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (profile.enabled && profile.valid) MaterialTheme.colorScheme.onTertiary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            Modifier.weight(1f).clickable(enabled = !vm.busy) { vm.start(i) }.padding(vertical = 14.dp)
                        ) {
                            Text(
                                profile.model,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (profile.valid) profile.url().host else tr("API key required", "Perlu kunci API"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val label = tr("Enable API", "Aktifkan API") + " " + (i + 1) + " " + profile.model
                        Switch(
                            profile.enabled,
                            { vm.setEnabled(i, it) },
                            modifier = Modifier.padding(end = 12.dp).testTag("apiSwitch$i")
                                .semantics { contentDescription = label },
                            enabled = !vm.busy,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onTertiary,
                                checkedTrackColor = MaterialTheme.colorScheme.tertiary,
                                checkedBorderColor = MaterialTheme.colorScheme.tertiary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.background,
                                uncheckedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )
                    }
                }
            }
        }
        if (vm.tested == false && vm.draft == null) Hint(tr("Save failed.","Gagal menyimpan."))
        Panel {
            Field(tr("System instruction (optional)", "Instruksi sistem (opsional)"), instruction, multi = true) { instruction = it }
            Hint(tr("Applies to all APIs and connection tests.", "Berlaku untuk semua API dan uji koneksi."))
            Button({ vm.instruction(instruction) }, enabled = !vm.busy && instruction != settings.systemInstruction) {
                Text(tr("Save instruction","Simpan instruksi"))
            }
        }
    }
}
