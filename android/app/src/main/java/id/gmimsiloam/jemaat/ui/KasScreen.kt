package id.gmimsiloam.jemaat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.gmimsiloam.jemaat.KasForm
import id.gmimsiloam.jemaat.KasState
import id.gmimsiloam.jemaat.data.DataFilter
import id.gmimsiloam.jemaat.data.KAS_IN
import id.gmimsiloam.jemaat.data.KAS_OUT
import id.gmimsiloam.jemaat.data.KasBook
import id.gmimsiloam.jemaat.data.KasEntry
import id.gmimsiloam.jemaat.data.KasLine
import id.gmimsiloam.jemaat.data.KasRef
import id.gmimsiloam.jemaat.data.KasSummary
import id.gmimsiloam.jemaat.data.MONTHS
import id.gmimsiloam.jemaat.data.Snapshot
import id.gmimsiloam.jemaat.data.kasMonth
import id.gmimsiloam.jemaat.data.kasServiceName
import id.gmimsiloam.jemaat.data.longDate
import id.gmimsiloam.jemaat.data.ref
import id.gmimsiloam.jemaat.data.rupiah
import java.time.YearMonth

/**
 * The cash books the user may read: a list of them (of the kolom and category
 * picked in the top bar), and the one opened. A single one opens by itself.
 */
@Composable
fun KasScreen(data: Snapshot, filter: DataFilter, state: KasState, onLoad: (KasRef) -> Unit, onForm: (KasForm) -> Unit) {
    val kolom = filter.kolomOf(data)
    val category = filter.category(data)
    val koloms = data.kas.filter { kolom == null || it.kolom == kolom }
    val bipras = data.kasBipra.filter { category == null || it.bipraId == category.id }
    val books = koloms + bipras
    var opened by rememberSaveable { mutableStateOf("") } // KasRef.query
    val single = books.singleOrNull()
    val ref = (single ?: books.firstOrNull { it.ref.query == opened })?.ref

    if (ref == null) {
        if (books.isEmpty()) Message("Tidak ada buku kas untuk pilihan di atas.") else BookList(koloms, bipras) { opened = it.query }
        return
    }
    BackHandler(enabled = single == null) { opened = "" }
    // again after each refresh (pulled down, or after a change)
    LaunchedEffect(ref, data.fetchedAt) { onLoad(ref) }
    val current = state.takeIf { it.ref == ref }
    BookPage(
        ref, data, current?.book, current?.error,
        onBack = if (single == null) ({ opened = "" }) else null,
        onRetry = { onLoad(ref) },
        onForm = onForm,
    )
}

@Composable
private fun BookList(koloms: List<KasSummary>, bipras: List<KasSummary>, onOpen: (KasRef) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf("Kas Kolom" to koloms, "Kas BIPRA" to bipras).filter { it.second.isNotEmpty() }.forEach { (title, books) ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (books.size > 1) Amount(books.sumOf { it.balance })
            }
            books.forEach { b ->
                Surface(
                    onClick = { onOpen(b.ref) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            b.name.ifEmpty { "Kolom ${b.kolom}" },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Amount(b.balance)
                    }
                }
            }
        }
    }
}

/** A balance: red below zero. */
@Composable
private fun Amount(n: Long) {
    Text(
        rupiah(n),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = if (n < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}

/** One book, a month at a time, laid out as on paper (and on the web). */
@Composable
private fun BookPage(
    ref: KasRef,
    data: Snapshot,
    book: KasBook?,
    error: String?,
    onBack: (() -> Unit)?,
    onRetry: () -> Unit,
    onForm: (KasForm) -> Unit,
) {
    val today = rememberToday()
    var month by rememberSaveable(ref.query) { mutableStateOf(YearMonth.from(today)) }
    val view = remember(book, month) { book?.let { kasMonth(it.entries, month) } }
    val services = remember(data.services) { data.services.associateBy { it.id } }
    var picking by rememberSaveable(ref.query) { mutableStateOf(false) }
    if (picking) {
        val used = remember(book) { book?.entries.orEmpty().mapTo(mutableSetOf()) { YearMonth.from(it.date) } }
        MonthPicker(month, YearMonth.from(today), used, onDismiss = { picking = false }) {
            month = it
            picking = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Semua buku kas") }
                }
                Text(ref.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        item(key = "month") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya")
                }
                TextButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                    Text(
                        "${MONTHS[month.monthValue - 1]} ${month.year}",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Pilih bulan dan tahun")
                }
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Bulan berikutnya")
                }
                TextButton(onClick = { month = YearMonth.from(today) }) { Text("Bulan ini") }
            }
        }
        if (error != null) {
            item(key = "error") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRetry) { Text("Coba lagi") }
                }
            }
        }
        if (view == null || book == null) {
            if (error == null) item(key = "loading") { Text("Memuat buku kas…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return@LazyColumn
        }
        if (book.canEdit) {
            item(key = "add") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { onForm(KasForm(ref, KAS_IN)) }, modifier = Modifier.weight(1f)) { Text("+ Kas Masuk") }
                    OutlinedButton(onClick = { onForm(KasForm(ref, KAS_OUT)) }, modifier = Modifier.weight(1f)) { Text("+ Kas Keluar") }
                }
            }
        }
        item(key = "balance") { KasTile("Saldo", view.closing, null, Modifier.fillMaxWidth()) }
        if (view.lines.isEmpty()) {
            item(key = "empty") {
                Text(
                    "Belum ada catatan kas di bulan ini.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        items(view.lines) { l ->
            Column {
                l.date?.let {
                    HorizontalDivider(Modifier.padding(bottom = 8.dp))
                    Text(longDate(it), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                when (l) {
                    is KasLine.Head -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (l.last && book.canEdit) {
                            TextButton(onClick = { onForm(KasForm(ref, l.entry.kind, date = l.entry.date, group = l.entry.group)) }) { Text("+ Baris") }
                        }
                    }
                    is KasLine.Item -> EntryRow(
                        l.entry,
                        l.entry.serviceId.takeIf { it.isNotEmpty() }
                            ?.let { id -> services[id]?.let { kasServiceName(it, ref.isBipra) } ?: l.entry.serviceLabel }.orEmpty(),
                        onClick = if (book.canEdit) ({ onForm(KasForm(ref, l.entry.kind, entry = l.entry)) }) else null,
                    )
                }
            }
        }
        item(key = "totals") {
            HorizontalDivider(Modifier.padding(bottom = 8.dp))
            Total("Jumlah kas masuk", view.totalIn)
            Total("Jumlah kas keluar", view.totalOut)
            Total("Saldo bulan lalu", view.opening)
            Total("Saldo", view.closing, bold = true)
        }
    }
}

/** Jump to a month: a year (‹ › or from a list) and its 12 months, those in [used] (with entries) marked with a dot. */
@Composable
private fun MonthPicker(selected: YearMonth, current: YearMonth, used: Set<YearMonth>, onDismiss: () -> Unit, onPick: (YearMonth) -> Unit) {
    var year by rememberSaveable { mutableIntStateOf(selected.year) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { year-- }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Tahun sebelumnya")
                }
                YearMenu(year, current.year, used, Modifier.weight(1f)) { year = it }
                IconButton(onClick = { year++ }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Tahun berikutnya")
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..12).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val ym = YearMonth.of(year, m)
                            MonthCell(ym, ym == selected, ym == current, ym in used, Modifier.weight(1f)) { onPick(ym) }
                        }
                    }
                }
                if (used.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Dot(MaterialTheme.colorScheme.primary)
                        Text("ada catatan kas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** The year, tapped: a list of years, newest first (all with entries, and at least the last five and the next). */
@Composable
private fun YearMenu(year: Int, current: Int, used: Set<YearMonth>, modifier: Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val usedYears = remember(used) { used.mapTo(mutableSetOf()) { it.year } }
    val years = (usedYears + listOf(year, current - 5, current + 1)).let { it.max() downTo it.min() }
    Box(modifier, contentAlignment = Alignment.Center) {
        TextButton(onClick = { open = true }) {
            Text("$year", style = MaterialTheme.typography.headlineSmall)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Pilih tahun")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            years.forEach { y ->
                val label = "$y" + if (y in usedYears) ", ada catatan" else ""
                DropdownMenuItem(
                    text = {
                        Text(
                            "$y",
                            fontWeight = if (y == year) FontWeight.Bold else FontWeight.Normal,
                            color = if (y == year) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clearAndSetSemantics { contentDescription = label },
                        )
                    },
                    trailingIcon = { if (y in usedYears) Dot(MaterialTheme.colorScheme.primary) },
                    onClick = {
                        open = false
                        onPick(y)
                    },
                )
            }
        }
    }
}

@Composable
private fun MonthCell(month: YearMonth, selected: Boolean, current: Boolean, used: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = MONTHS[month.monthValue - 1]
    val label = "$name ${month.year}" + if (used) ", ada catatan" else ""
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = if (current && !selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(vertical = 10.dp).clearAndSetSemantics { contentDescription = label },
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(name.take(3), style = MaterialTheme.typography.titleSmall)
            Dot(if (!used) Color.Transparent else if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(6.dp).background(color, CircleShape))
}

/** An entry: its text (and ibadah, No. bukti) and the amount, + in or − out; tapped: the form. */
@Composable
private fun EntryRow(e: KasEntry, ibadah: String, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Ubah catatan", onClick = onClick) else Modifier)
            .padding(start = if (e.group.isEmpty()) 0.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(e.description.ifEmpty { ibadah }, style = MaterialTheme.typography.bodyLarge)
            val more = listOfNotNull(
                ibadah.takeIf { it.isNotEmpty() && e.description.isNotEmpty() }?.let { (if (e.kind == KAS_IN) "Dari " else "Untuk ") + it },
                e.ref.takeIf { it.isNotEmpty() }?.let { "No. $it" },
            ).joinToString(" · ")
            if (more.isNotEmpty()) {
                Text(more, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            (if (e.kind == KAS_IN) "+" else "−") + rupiah(e.amount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (e.kind == KAS_IN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Total(label: String, n: Long, bold: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(rupiah(n), fontWeight = weight, color = if (n < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}
