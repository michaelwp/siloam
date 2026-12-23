package id.gmimsiloam.jemaat.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/**
 * A cash book's totals as the server sums them (for the books the user may
 * read): a kolom's (Kas Kolom), or a BIPRA category's (Kas BIPRA: [bipraId]
 * and [name] set, [kolom] 0). The balance, and the cash in and out of [month].
 */
data class KasSummary(
    val kolom: Int,
    val totalIn: Long,
    val totalOut: Long,
    /** "2026-11": the month of [monthIn] and [monthOut] */
    val month: String,
    val monthIn: Long,
    val monthOut: Long,
    val bipraId: String = "",
    val name: String = "",
) {
    val balance: Long get() = totalIn - totalOut
}

fun parseKas(json: String): List<KasSummary> {
    val a = JSONArray(json)
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        KasSummary(
            kolom = o.optInt("kolom"),
            totalIn = o.optLong("in"),
            totalOut = o.optLong("out"),
            month = o.optString("month"),
            monthIn = o.optLong("monthIn"),
            monthOut = o.optLong("monthOut"),
            bipraId = o.optString("bipraId"),
            name = o.optString("name"),
        )
    }
}

/** "Rp 1.250.000" ("-Rp 300.000" below zero), as on the web. */
fun rupiah(n: Long): String {
    val digits = kotlin.math.abs(n).toString().reversed().chunked(3).joinToString(".").reversed()
    return (if (n < 0) "-" else "") + "Rp " + digits
}

/** "November 2026" from "2026-11" ("" if it is not a month). */
fun monthLabel(month: String): String {
    val m = month.drop(5).toIntOrNull() ?: return ""
    return if (m in 1..12) "${MONTHS[m - 1]} ${month.take(4)}" else ""
}

const val KAS_IN = "in"
const val KAS_OUT = "out"

/** Which cash book: a kolom's ([kolom] > 0), or a BIPRA category's ([bipraId]; [name]: the category's). */
data class KasRef(val kolom: Int = 0, val bipraId: String = "", val name: String = "") {
    val isBipra get() = bipraId.isNotEmpty()

    /** "Kas Kolom 3", "Kas BIPRA Pemuda" */
    val title get() = if (isBipra) "Kas BIPRA $name" else "Kas Kolom $kolom"
    val query get() = if (isBipra) "bipra=$bipraId" else "kolom=$kolom"

    /** The book's ibadah: a kolom's own, or (in any kolom) of the jenis linked to the category. */
    fun services(data: Snapshot): List<Service> {
        if (!isBipra) return data.services.filter { it.kolom == kolom }
        val linked = data.types.filter { it.bipraId == bipraId }.map { it.id }.toSet()
        return data.services.filter { it.typeId in linked }
    }
}

val KasSummary.ref get() = KasRef(kolom, bipraId, name)

/** One line of a cash book. */
data class KasEntry(
    val id: String,
    val kind: String,
    val date: LocalDate,
    val amount: Long,
    /** the ibadah the cash is from or for ("" = another source or use, told by [description]) */
    val serviceId: String = "",
    /** that ibadah's name when saved (it may be deleted since) */
    val serviceLabel: String = "",
    val description: String = "",
    /** the judul: heading lines ("\n" between) the entry is listed under */
    val group: String = "",
    /** No. bukti */
    val ref: String = "",
    val createdBy: String = "",
    val updatedBy: String = "",
) {
    val signed get() = if (kind == KAS_IN) amount else -amount
}

/** A cash book, oldest entry first; [canEdit]: the user may add, change and delete entries. */
data class KasBook(val entries: List<KasEntry>, val canEdit: Boolean)

fun parseKasBook(json: String): KasBook {
    val o = JSONObject(json)
    fun JSONObject.str(key: String) = if (isNull(key)) "" else optString(key)
    val a = o.optJSONArray("entries") ?: JSONArray()
    return KasBook(
        entries = (0 until a.length()).map {
            val e = a.getJSONObject(it)
            KasEntry(
                id = e.str("id"),
                kind = e.str("kind"),
                date = LocalDate.parse(e.str("date").take(10)),
                amount = e.optLong("amount"),
                serviceId = e.str("serviceId"),
                serviceLabel = e.str("serviceLabel"),
                description = e.str("description"),
                group = e.str("group"),
                ref = e.str("ref"),
                createdBy = e.str("createdBy"),
                updatedBy = e.str("updatedBy"),
            )
        },
        canEdit = o.optBoolean("canEdit"),
    )
}

/** What the form sends: a new entry of [book], or the new content of one. */
data class KasInput(
    val book: KasRef,
    val kind: String,
    val date: LocalDate,
    val amount: Long,
    val serviceId: String,
    val description: String,
    val group: String,
    val ref: String,
) {
    /** What is still missing (the server checks the same, and the rest), or null. */
    fun problem(fromService: Boolean): String? = when {
        amount <= 0 -> "Isi jumlah lebih dari 0"
        fromService && serviceId.isEmpty() -> "Pilih ibadahnya"
        !fromService && description.isBlank() ->
            if (kind == KAS_IN) "Tulis keterangan sumber kas" else "Tulis keterangan penggunaan kas"
        group.lines().count { it.isNotBlank() } > KAS_GROUP_LINES -> "Judul paling banyak $KAS_GROUP_LINES baris"
        else -> null
    }

    fun toJson(): JSONObject = JSONObject()
        .put("kolom", if (book.isBipra) 0 else book.kolom)
        .put("bipraId", book.bipraId)
        .put("kind", kind)
        .put("date", "${date}T00:00:00Z")
        .put("amount", amount)
        .put("serviceId", serviceId)
        .put("description", description)
        .put("group", group)
        .put("ref", ref)
}

/** The server's limits (internal/api/kas.go). */
const val KAS_GROUP_LINES = 4
const val KAS_GROUP_MAX = 200
const val KAS_DESCRIPTION_MAX = 300
const val KAS_REF_MAX = 20

/**
 * A line of a month: a heading ([Head]; [Head.last]: its last line, so another
 * entry can be added under it) or an entry. [date]: only on a block's first line.
 */
sealed interface KasLine {
    val entry: KasEntry
    val date: LocalDate?

    data class Head(override val entry: KasEntry, val text: String, override val date: LocalDate?, val last: Boolean) : KasLine
    data class Item(override val entry: KasEntry, override val date: LocalDate?) : KasLine
}

/** A month of a book as on paper: its lines, Jumlah in and out, Saldo Bulan Lalu ([opening]) and Saldo ([closing]). */
data class KasMonth(val opening: Long, val totalIn: Long, val totalOut: Long, val lines: List<KasLine>) {
    val closing get() = opening + totalIn - totalOut
}

fun kasMonth(entries: List<KasEntry>, month: YearMonth): KasMonth {
    val own = entries.filter { YearMonth.from(it.date) == month }
    return KasMonth(
        opening = entries.filter { YearMonth.from(it.date) < month }.sumOf { it.signed },
        totalIn = own.filter { it.kind == KAS_IN }.sumOf { it.amount },
        totalOut = own.filter { it.kind != KAS_IN }.sumOf { it.amount },
        lines = kasLines(own),
    )
}

/**
 * Entries (oldest first) as the lines of the paper book, as on the web
 * (kasBook.ts): those of a day under the same heading are pulled together
 * where the heading first comes; a heading that adds lines to the one before
 * it on the same day goes on in the same block.
 */
fun kasLines(entries: List<KasEntry>): List<KasLine> {
    val first = mutableMapOf<Pair<LocalDate, String>, Int>()
    entries.forEachIndexed { i, e -> if (e.group.isNotEmpty()) first.putIfAbsent(e.date to e.group, i) }
    val ordered = entries.withIndex()
        .sortedWith(compareBy({ it.value.date }, { (i, e) -> first[e.date to e.group] ?: i }, { it.index }))
        .map { it.value }
    fun heading(e: KasEntry) = if (e.group.isEmpty()) emptyList() else e.group.split('\n')

    val out = mutableListOf<KasLine>()
    var prev: KasEntry? = null
    for (e in ordered) {
        val own = heading(e)
        val before = prev?.takeIf { it.date == e.date }?.let(::heading).orEmpty()
        val goesOn = before.isNotEmpty() && own.take(before.size) == before
        val added = if (goesOn) own.drop(before.size) else own
        added.forEachIndexed { i, text ->
            out += KasLine.Head(e, text, e.date.takeIf { !goesOn && i == 0 }, last = i == added.lastIndex)
        }
        out += KasLine.Item(e, e.date.takeIf { !goesOn && own.isEmpty() })
        prev = e
    }
    return out
}

/** "Ibadah Kolom · Kel. Umboh · Sel, 3 Nov 2026" (a BIPRA book: with the kolom). */
fun kasServiceName(s: Service, withKolom: Boolean) = listOfNotNull(
    "Ibadah ${s.typeName}",
    s.kolomText.takeIf { withKolom },
    s.host.takeIf { it.isNotEmpty() }?.let { "Kel. $it" },
    "${shortDate(s.date)} ${s.date.year}",
).joinToString(" · ")
