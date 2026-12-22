// The cash book laid out as it is kept on paper (a Kas Kolom book in Excel):
// a month at a time, entries of a day under the same heading as one block,
// with Jumlah, Saldo Bulan Lalu and Saldo. For the Kas page and its Excel file.
import type { KasEntry } from './api'
import { longDate, MONTHS } from './format'
import { sheetName, type Cell, type Sheet } from './xlsx'

/** "" = the whole book, else a month "2026-11". */
export type Period = string

export function periodLabel(p: Period) {
  if (!p) return 'sepanjang waktu'
  const [y, m] = p.split('-').map(Number)
  return `${MONTHS[m - 1]} ${y}`
}

/**
 * A line of a month: a heading line (no amount; date set on a block's first
 * line, last on a heading's last line) or an entry.
 */
export type Line =
  | { kind: 'head'; entry: KasEntry; text: string; date: string | null; first: boolean; last: boolean }
  | { kind: 'entry'; entry: KasEntry; date: string | null; first: boolean }

export type MonthView = {
  month: string // "2026-11"
  opening: number // Saldo Bulan Lalu
  in: number
  out: number
  closing: number // Saldo
  lines: Line[]
}

export type BookView = {
  opening: number
  in: number
  out: number
  closing: number
  months: MonthView[] // the month asked for; or every month from the first entry's to the last's
}

/** "2026-11" → "2026-12" */
function nextMonth(m: string) {
  const [y, mo] = m.split('-').map(Number)
  return mo === 12 ? `${y + 1}-01` : `${y}-${String(mo + 1).padStart(2, '0')}`
}

/** The months of the period, each with its lines and totals, and the period's totals. */
export function bookView(entries: KasEntry[], period: Period): BookView {
  const months: string[] = []
  if (period) months.push(period)
  else if (entries.length) {
    const last = entries[entries.length - 1].date.slice(0, 7)
    for (let m = entries[0].date.slice(0, 7); m <= last; m = nextMonth(m)) months.push(m)
  }
  let balance = 0
  let i = 0
  // before the period (oldest first)
  while (i < entries.length && months.length && entries[i].date.slice(0, 7) < months[0]) {
    const e = entries[i++]
    balance += e.kind === 'in' ? e.amount : -e.amount
  }
  const v: BookView = { opening: balance, in: 0, out: 0, closing: 0, months: [] }
  for (const month of months) {
    const mv: MonthView = { month, opening: balance, in: 0, out: 0, closing: 0, lines: [] }
    const own: KasEntry[] = []
    while (i < entries.length && entries[i].date.slice(0, 7) === month) own.push(entries[i++])
    for (const e of own) {
      if (e.kind === 'in') mv.in += e.amount
      else mv.out += e.amount
    }
    balance += mv.in - mv.out
    mv.closing = balance
    mv.lines = layout(own)
    v.in += mv.in
    v.out += mv.out
    v.months.push(mv)
  }
  v.closing = balance
  return v
}

const lines = (group: string) => (group ? group.split('\n') : [])

/** a starts with all of b's lines */
const startsWith = (a: string[], b: string[]) => b.length > 0 && b.length <= a.length && b.every((l, i) => a[i] === l)

/**
 * A month's entries (oldest first) as the lines of the paper book. Entries
 * of a day under the same heading are pulled together where the heading
 * first comes; a heading that adds lines to the one before it on the same
 * day (the block's "bingkisan natal") goes on in the same block.
 */
export function layout(entries: KasEntry[]): Line[] {
  const rank = new Map<string, number>()
  entries.forEach((e, i) => {
    const k = `${e.date}\n${e.group}`
    if (e.group && !rank.has(k)) rank.set(k, i)
  })
  const ordered = entries
    .map((e, i) => ({ e, r: e.group ? rank.get(`${e.date}\n${e.group}`)! : i, i }))
    .toSorted((a, b) => a.e.date.localeCompare(b.e.date) || a.r - b.r || a.i - b.i)
    .map((x) => x.e)

  const out: Line[] = []
  let prev: KasEntry | null = null
  for (const e of ordered) {
    const own = lines(e.group)
    const before = prev && prev.date === e.date ? lines(prev.group) : []
    if (own.length && startsWith(own, before)) {
      // the same block: only the heading lines it adds
      const extra = own.slice(before.length)
      extra.forEach((text, k) =>
        out.push({ kind: 'head', entry: e, text, date: null, first: false, last: k === extra.length - 1 }),
      )
      out.push({ kind: 'entry', entry: e, date: null, first: false })
    } else {
      own.forEach((text, k) =>
        out.push({ kind: 'head', entry: e, text, date: k ? null : e.date, first: !k, last: k === own.length - 1 }),
      )
      out.push({ kind: 'entry', entry: e, date: own.length ? null : e.date, first: !own.length })
    }
    prev = e
  }
  return out
}

const money = (v: number | null): Cell => (v === null ? null : { v, style: 'money' })
const bold = (v: string): Cell => ({ v, style: 'bold' })

/** A sheet name in a formula: 'November 2024' (quotes doubled). */
const sheetRef = (name: string) => `'${sheetName(name).replaceAll("'", "''")}'`

/**
 * The book as Excel sheets laid out like the paper kas book: a sheet per
 * month (No, Tanggal, Uraian, Penerimaan, Pengeluaran; a blank row between
 * blocks), then Jumlah, Saldo Bulan Lalu (the month before's Saldo, linked
 * to its sheet) and Saldo, as formulas. text: an entry's Uraian.
 */
export function kasSheets(title: string, view: BookView, text: (e: KasEntry) => string): Sheet[] {
  const sheets: Sheet[] = []
  let prev: { name: string; saldoRow: number } | null = null
  for (const m of view.months) {
    const name = periodLabel(m.month)
    const rows: Cell[][] = [
      [null, null, bold(title)],
      [bold(name)],
      ['No', 'Tanggal', 'U r a i a n', 'Penerimaan', 'Pengeluaran'].map(bold),
      [],
    ]
    for (const l of m.lines) {
      if (l.first && rows.length > 4) rows.push([])
      const date = l.date && longDate(l.date)
      if (l.kind === 'head') rows.push([null, date, l.text])
      else
        rows.push([
          l.entry.ref,
          date,
          text(l.entry),
          money(l.entry.kind === 'in' ? l.entry.amount : null),
          money(l.entry.kind === 'out' ? l.entry.amount : null),
        ])
    }
    rows.push([], [])
    const sum = rows.length + 1 // the Jumlah row, as Excel counts (from 1)
    rows.push(
      [
        null,
        null,
        bold('Jumlah'),
        { f: `SUM(D5:D${sum - 1})`, v: m.in, style: 'moneyBold' },
        { f: `SUM(E5:E${sum - 1})`, v: m.out, style: 'moneyBold' },
      ],
      [
        null,
        null,
        bold('Saldo Bulan Lalu'),
        prev
          ? { f: `${sheetRef(prev.name)}!D${prev.saldoRow}`, v: m.opening, style: 'money' }
          : money(m.opening),
      ],
      [null, null, bold('Saldo'), { f: `D${sum}+D${sum + 1}-E${sum}`, v: m.closing, style: 'moneyBold' }],
    )
    sheets.push({ name, rows, widths: [7, 18, 56, 15, 15] })
    prev = { name, saldoRow: sum + 2 }
  }
  return sheets
}
