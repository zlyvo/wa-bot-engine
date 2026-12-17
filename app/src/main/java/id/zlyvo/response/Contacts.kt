package id.zlyvo.response

import android.Manifest
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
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

private suspend fun Context.phoneBook(): List<String> = withContext(Dispatchers.IO) {
    val rows = linkedSetOf<String>()
    val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER)
    checkNotNull(contentResolver.query(Phone.CONTENT_URI, columns, null, null,
        Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")).use { cursor ->
        while (cursor.moveToNext()) {
            ensureActive()
            val number = cursor.getString(1) ?: continue
            if (number.phoneDigits() != null)
                rows.add(contactRow(cursor.getString(0).orEmpty(), number, cursor.getString(2)))
        }
    }
    rows.toList()
}

@Composable
fun ContactSelection(raw: String, excluded: Boolean, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val selected = remember(raw) { contactEntries(raw) }
    var open by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
        open = it
    }
    val title = if (excluded) tr("Exclude contacts","Kecualikan kontak") else tr("Choose contacts","Pilih kontak")
    Button({
        if (context.hasContacts()) { denied = false; open = true }
        else permission.launch(Manifest.permission.READ_CONTACTS)
    }, Modifier.fillMaxWidth()) { Text(title) }
    if (denied) Hint(tr("Allow Contacts in Android app permissions to choose contacts.",
        "Izinkan akses Kontak di izin aplikasi Android untuk memilih kontak."))
    if (selected.isNotEmpty()) {
        Hint(selected.size.toString() + tr(" selected"," dipilih") + " · " +
            selected.take(3).joinToString { it.substringBefore('\t') } + if (selected.size > 3) "…" else "")
        TextButton({ onChange("") }) { Text(tr("Clear selection","Hapus pilihan")) }
    }
    if (open) {
        var rows by remember { mutableStateOf<List<String>?>(null) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            try { rows = context.phoneBook() }
            catch (e: CancellationException) { throw e }
            catch (_: RuntimeException) { failed = true }
        }
        ContactDialog(title, rows, selected, failed, { open = false }) {
            onChange(it.joinToString("\n"))
            open = false
        }
    }
}

@Composable
fun ContactDialog(title: String, rows: List<String>?, selected: List<String>, failed: Boolean,
                  dismiss: () -> Unit, applySelection: (List<String>) -> Unit) {
    val chosen = remember { mutableStateMapOf<String, Boolean>().apply { selected.forEach { put(it, true) } } }
    var search by remember { mutableStateOf("") }
    val all = remember(rows, selected) { (selected + rows.orEmpty()).distinct() }
    val filtered = remember(all, search) {
        val term = search.trim()
        all.filter { it.contains(term, ignoreCase = true) }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(tr("Search contacts","Cari kontak"), search) { search = it }
            if (rows == null && !failed) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) Hint(tr("Cannot read contacts.","Kontak tidak dapat dibaca."))
            if (rows != null && filtered.isEmpty()) Hint(tr("No contacts found","Kontak tidak ditemukan"))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(filtered, key = { it }) { entry ->
                    val checked = chosen.containsKey(entry)
                    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                        if (it) chosen[entry] = true else chosen.remove(entry)
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(entry.substringBefore('\t'))
                            if ('\t' in entry) Hint(entry.substringAfter('\t').substringBefore('\t'))
                        }
                    }
                }
            }
            Hint(tr("Names can match when WhatsApp omits the number.", "Nama bisa cocok jika nomor tidak tersedia."))
        }
    }, confirmButton = {
        Button({ applySelection(all.filter { chosen.containsKey(it) }) }) {
            Text(tr("Done","Selesai") + " (" + chosen.size + ")")
        }
    }, dismissButton = { TextButton(dismiss) { Text(tr("Cancel","Batal")) } })
}
