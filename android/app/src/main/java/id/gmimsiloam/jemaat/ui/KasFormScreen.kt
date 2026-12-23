@file:OptIn(ExperimentalMaterial3Api::class)

package id.gmimsiloam.jemaat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import id.gmimsiloam.jemaat.KasForm
import id.gmimsiloam.jemaat.data.KAS_DESCRIPTION_MAX
import id.gmimsiloam.jemaat.data.KAS_GROUP_MAX
import id.gmimsiloam.jemaat.data.KAS_IN
import id.gmimsiloam.jemaat.data.KAS_OUT
import id.gmimsiloam.jemaat.data.KAS_REF_MAX
import id.gmimsiloam.jemaat.data.KasEntry
import id.gmimsiloam.jemaat.data.KasInput
import id.gmimsiloam.jemaat.data.Service
import id.gmimsiloam.jemaat.data.Snapshot
import id.gmimsiloam.jemaat.data.kasServiceName
import id.gmimsiloam.jemaat.data.longDate
import id.gmimsiloam.jemaat.data.rupiah
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Adds, changes or deletes a cash book entry, with the same fields as on the web. */
@Composable
fun KasFormScreen(
    form: KasForm,
    data: Snapshot,
    /** the book's entries, for the headings already used */
    entries: List<KasEntry>,
    onSave: (KasInput) -> Unit,
    onDelete: (KasEntry) -> Unit,
    onClose: () -> Unit,
) {
    val entry = form.entry
    val today = rememberToday()
    val services = remember(data, form.book) { form.book.services(data) }
    var kind by rememberSaveable { mutableStateOf(form.kind) }
    var date by rememberSaveable { mutableStateOf(entry?.date ?: form.date ?: today) }
    var amount by rememberSaveable { mutableStateOf(entry?.amount?.toString().orEmpty()) }
    var fromService by rememberSaveable {
        mutableStateOf(if (entry != null) entry.serviceId.isNotEmpty() else form.group.isEmpty() && form.kind == KAS_IN)
    }
    var serviceId by rememberSaveable { mutableStateOf(entry?.serviceId.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(entry?.description.orEmpty()) }
    var group by rememberSaveable { mutableStateOf(entry?.group ?: form.group) }
    var ref by rememberSaveable { mutableStateOf(entry?.ref.orEmpty()) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickService by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    // a corrected field clears the complaint about it
    LaunchedEffect(amount, fromService, serviceId, description, group, kind) { problem = null }

    // Back (easily swiped by accident) asks before dropping what was typed
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val typed = amount != entry?.amount?.toString().orEmpty() || description != entry?.description.orEmpty() ||
        serviceId != entry?.serviceId.orEmpty() || group != (entry?.group ?: form.group) || ref != entry?.ref.orEmpty()
    BackHandler { if (typed && !form.busy) confirmLeave = true else onClose() }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Buang isian ini?") },
            text = { Text("Catatan kas ini belum disimpan.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onClose() }) { Text("Buang") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Lanjut mengisi") } },
        )
    }

    if (pickDate) {
        PickDate(date, onPick = { date = it; pickDate = false }, onDismiss = { pickDate = false })
    }
    if (pickService) {
        PickService(
            services, today, form.book.isBipra,
            onPick = { s ->
                serviceId = s.id
                // the cash is usually counted on the day of the ibadah
                if (entry == null) date = s.date
                pickService = false
            },
            onDismiss = { pickService = false },
        )
    }
    if (confirmDelete && entry != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus catatan kas?") },
            text = { Text("${if (entry.kind == KAS_IN) "Kas masuk" else "Kas keluar"} ${rupiah(entry.amount)}, ${longDate(entry.date)}.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(entry) }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (entry != null) "Ubah Catatan Kas" else if (kind == KAS_IN) "Kas Masuk" else "Kas Keluar",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(form.book.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose, enabled = !form.busy) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Batal") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == KAS_IN, onClick = { kind = KAS_IN }, label = { Text("Kas masuk") })
                FilterChip(selected = kind == KAS_OUT, onClick = { kind = KAS_OUT }, label = { Text("Kas keluar") })
            }
            AmountField(amount) { amount = it }
            Labeled("Tanggal") {
                OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) { Text(longDate(date)) }
            }
            Labeled(if (kind == KAS_IN) "Sumber kas" else "Digunakan untuk") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = fromService, onClick = { fromService = true }, label = { Text("Ibadah") })
                    FilterChip(selected = !fromService, onClick = { fromService = false }, label = { Text("Lainnya") })
                }
                if (fromService) {
                    OutlinedButton(onClick = { pickService = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            when {
                                serviceId.isEmpty() -> "Pilih ibadah…"
                                // not in the schedule any more: the name it was saved with
                                else -> services.firstOrNull { it.id == serviceId }?.let { kasServiceName(it, form.book.isBipra) }
                                    ?: entry?.serviceLabel.orEmpty().ifEmpty { "Ibadah" }
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(KAS_DESCRIPTION_MAX) },
                label = { Text(if (fromService) "Keterangan (opsional)" else "Keterangan") },
                placeholder = { Text(if (kind == KAS_IN) "mis. Persembahan syukur, iuran" else "mis. Konsumsi ibadah, alat tulis") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = group,
                onValueChange = { group = it.take(KAS_GROUP_MAX) },
                label = { Text("Judul (opsional)") },
                placeholder = { Text("mis. Setoran derma") },
                supportingText = { Text("Catatan di tanggal yang sama dengan judul yang sama tampil bersama di bawahnya.") },
                modifier = Modifier.fillMaxWidth(),
            )
            val dayGroups = entries.filter { it.date == date && it.group.isNotEmpty() }.map { it.group }.distinct() - group
            if (dayGroups.isNotEmpty()) {
                Labeled("Judul yang sudah ada di tanggal ini") {
                    dayGroups.forEach { g ->
                        FilterChip(selected = false, onClick = { group = g }, label = { Text(g.replace("\n", " · ")) })
                    }
                }
            }
            OutlinedTextField(
                value = ref,
                onValueChange = { ref = it.take(KAS_REF_MAX) },
                label = { Text("No. bukti (opsional)") },
                placeholder = { Text("mis. kwt, nota 1") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            (problem ?: form.error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onClose, enabled = !form.busy, modifier = Modifier.weight(1f)) { Text("Batal") }
                Button(
                    onClick = {
                        val input = KasInput(
                            form.book, kind, date, amount.toLongOrNull() ?: 0,
                            serviceId = if (fromService) serviceId else "",
                            description = description, group = group, ref = ref,
                        )
                        problem = input.problem(fromService)
                        if (problem == null) onSave(input)
                    },
                    enabled = !form.busy,
                    modifier = Modifier.weight(1f),
                ) { Text(if (form.busy) "Menyimpan…" else "Simpan") }
            }
            if (entry != null) {
                TextButton(onClick = { confirmDelete = true }, enabled = !form.busy) {
                    Text("Hapus catatan ini", color = MaterialTheme.colorScheme.error)
                }
                Text(
                    "Dicatat ${entry.createdBy}" + if (entry.updatedBy.isNotEmpty()) " · diubah ${entry.updatedBy}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** Whole rupiah, shown with dots ("1.250.000") while typing; [digits] without them. */
@Composable
private fun AmountField(digits: String, onChange: (String) -> Unit) {
    val shown = digits.toLongOrNull()?.let { rupiah(it).removePrefix("Rp ") }.orEmpty()
    OutlinedTextField(
        // the cursor stays at the end: the dots move while typing
        value = TextFieldValue(shown, TextRange(shown.length)),
        onValueChange = { v -> onChange(v.text.filter { it in '0'..'9' }.trimStart('0').take(13)) },
        label = { Text("Jumlah") },
        prefix = { Text("Rp ") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PickDate(date: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // the picker works in UTC days
    val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) { Text("Pilih") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    ) { DatePicker(state) }
}

/** The book's ibadah: those held, the latest first, then those to come. */
@Composable
private fun PickService(services: List<Service>, today: LocalDate, withKolom: Boolean, onPick: (Service) -> Unit, onDismiss: () -> Unit) {
    val (held, coming) = services.partition { it.date <= today }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih ibadah") },
        text = {
            if (services.isEmpty()) Text("Belum ada jadwal ibadah untuk buku kas ini. Pilih \"Lainnya\" dan tulis keterangannya.")
            LazyColumn {
                listOf("Sudah berlangsung" to held.sortedByDescending { it.date }, "Akan datang" to coming.sortedBy { it.date })
                    .filter { it.second.isNotEmpty() }
                    .forEach { (title, list) ->
                        item(key = title) {
                            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                        }
                        items(list, key = { it.id }) { s ->
                            Text(kasServiceName(s, withKolom), modifier = Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 12.dp))
                        }
                    }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
