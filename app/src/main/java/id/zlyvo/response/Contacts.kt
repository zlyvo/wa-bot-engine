package id.zlyvo.response

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.PhoneLookup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private fun Context.hasContacts() =
    checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

// Called on the listener's IO dispatcher. Never load or persist the address book.
fun Context.isSavedContact(input: Incoming): Boolean {
    if (!hasContacts()) return false
    val sender = input.sender.trim()
    val number = input.phone.ifBlank { sender }
    return try {
        if (number.phoneDigits() != null) {
            val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            contentResolver.query(uri, arrayOf(PhoneLookup._ID), null, null, null)
                ?.use { it.moveToFirst() } == true
        } else if (sender.isNotEmpty()) {
            contentResolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID),
                "${Contacts.DISPLAY_NAME_PRIMARY} = ? COLLATE NOCASE AND ${Contacts.HAS_PHONE_NUMBER} = 1",
                arrayOf(sender), null)?.use { it.count == 1 } == true
        } else false
    } catch (_: RuntimeException) { false }
}

@Composable
fun AudiencePicker(selected: Audience, select: (Audience) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasContacts()) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val labels = listOf(tr("Everyone","Semua orang"), tr("Contact list","Daftar kontak"),
        tr("Except contact","Kecuali kontak"), tr("Only contact","Hanya kontak"))
    Heading(tr("Reply to","Balas kepada"))
    Column(Modifier.selectableGroup()) {
        Audience.entries.forEach { mode ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected == mode,
                role = Role.RadioButton, onClick = {
                    select(mode)
                    if (mode == Audience.CONTACTS && !context.hasContacts())
                        request.launch(Manifest.permission.READ_CONTACTS)
                }), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected == mode, onClick = null)
                Text(labels[mode.ordinal], Modifier.padding(start = 12.dp))
            }
        }
    }
    if (selected == Audience.CONTACTS) {
        Hint(tr("Checks saved phone numbers locally. If unavailable, a unique contact name can match. Names can be impersonated.",
            "Nomor dicek di HP. Jika tidak tersedia, nama kontak unik dapat cocok. Nama bisa ditiru."))
        if (!granted) TextButton({ request.launch(Manifest.permission.READ_CONTACTS) }) {
            Text(tr("Allow contacts to use this rule","Izinkan akses kontak untuk aturan ini"))
        }
    }
}
