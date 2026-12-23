package id.gmimsiloam.jemaat.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class KasTest {
    @Test
    fun rupiahLikeTheWeb() {
        assertEquals("Rp 0", rupiah(0))
        assertEquals("Rp 950", rupiah(950))
        assertEquals("Rp 1.250.000", rupiah(1_250_000))
        assertEquals("-Rp 300.000", rupiah(-300_000))
    }

    @Test
    fun parsesTheSummary() {
        val s = parseKas("""[{"kolom":3,"in":1500000,"out":300000,"count":4,"last":"2026-11-02T00:00:00Z","month":"2026-11","monthIn":500000,"monthOut":0}]""")
        assertEquals(listOf(KasSummary(3, 1_500_000, 300_000, "2026-11", 500_000, 0)), s)
        assertEquals(1_200_000, s[0].balance)
        assertEquals("November 2026", monthLabel(s[0].month))
    }

    @Test
    fun parsesABipraSummary() {
        val s = parseKas("""[{"kolom":0,"bipraId":"p1","name":"Pemuda","in":200000,"out":50000,"count":2,"last":null,"month":"2026-11","monthIn":200000,"monthOut":0}]""")
        assertEquals(KasSummary(0, 200_000, 50_000, "2026-11", 200_000, 0, bipraId = "p1", name = "Pemuda"), s[0])
    }

    private fun e(id: String, day: Int, amount: Long, group: String = "", kind: String = KAS_IN, month: Int = 11) =
        KasEntry(id, kind, LocalDate.of(2026, month, day), amount, group = group)

    @Test
    fun parsesABook() {
        val b = parseKasBook(
            """{"kolom":3,"canEdit":true,"entries":[
              {"id":"a","kind":"in","date":"2026-11-03T00:00:00Z","amount":1250000,"serviceId":"s1","serviceLabel":"Ibadah Kolom","description":"","group":"Derma\nKel. X","ref":"1","createdBy":"budi"},
              {"id":"b","kind":"out","date":"2026-11-04T00:00:00Z","amount":5000,"serviceId":null,"serviceLabel":"","description":"Lilin","createdBy":"budi"}]}""",
        )
        assertTrue(b.canEdit)
        assertEquals(KasEntry("a", KAS_IN, LocalDate.of(2026, 11, 3), 1_250_000, "s1", "Ibadah Kolom", "", "Derma\nKel. X", "1", "budi"), b.entries[0])
        assertEquals("", b.entries[1].serviceId)
        assertEquals(-5000, b.entries[1].signed)
    }

    @Test
    fun aMonthWithItsBalances() {
        val all = listOf(e("a", 5, 100, month = 10), e("b", 6, 30, kind = KAS_OUT, month = 10), e("c", 1, 50), e("d", 2, 20, kind = KAS_OUT), e("e", 1, 999, month = 12))
        val m = kasMonth(all, YearMonth.of(2026, 11))
        assertEquals(listOf(70L, 50L, 20L, 100L), listOf(m.opening, m.totalIn, m.totalOut, m.closing))
        assertEquals(1099, kasMonth(all, YearMonth.of(2027, 1)).closing)
    }

    /** As kasBook.ts lays it out: a day's entries of one judul together, a longer judul goes on in the block. */
    @Test
    fun laysOutTheBlocks() {
        val d = LocalDate.of(2026, 11, 1)
        val a = e("a", 1, 1, "Derma")
        val b = e("b", 1, 2)
        val c = e("c", 1, 3, "Derma")
        val x = e("x", 1, 4, "Derma\nKel. X")
        assertEquals(
            listOf(
                KasLine.Head(a, "Derma", d, last = true), KasLine.Item(a, null), KasLine.Item(c, null),
                KasLine.Item(b, d),
                KasLine.Head(x, "Derma", d, last = false), KasLine.Head(x, "Kel. X", null, last = true), KasLine.Item(x, null),
            ),
            kasLines(listOf(a, b, c, x)),
        )
        assertEquals(
            listOf(KasLine.Head(a, "Derma", d, last = true), KasLine.Item(a, null), KasLine.Head(x, "Kel. X", null, last = true), KasLine.Item(x, null)),
            kasLines(listOf(a, x)),
        )
    }

    @Test
    fun checksAndSendsTheForm() {
        val i = KasInput(KasRef(bipraId = "p1", name = "Pemuda"), KAS_OUT, LocalDate.of(2026, 11, 3), 5000, "", "Lilin", "", "")
        assertNull(i.problem(fromService = false))
        assertEquals("Pilih ibadahnya", i.problem(fromService = true))
        assertEquals("Isi jumlah lebih dari 0", i.copy(amount = 0).problem(false))
        assertEquals("Tulis keterangan penggunaan kas", i.copy(description = " ").problem(false))
        val o = i.toJson()
        assertEquals("p1", o.getString("bipraId"))
        assertEquals(0, o.getInt("kolom"))
        assertEquals("2026-11-03T00:00:00Z", o.getString("date"))
        assertEquals(3, i.copy(book = KasRef(3)).toJson().getInt("kolom"))
    }
}
