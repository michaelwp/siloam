import { useCallback, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import {
  kasApi,
  type BipraCategory,
  type KasBook,
  type KasEntry,
  type KasKind,
  type KasSummary,
  type KasTarget,
  type Service,
  type User,
} from '../api'
import { bipraOnly, managesBipraKas, managesKas, useAuth } from '../auth'
import { KasTile } from '../components/KasStatus'
import { ConfirmDelete, Field, FormShell, Modal, PageHeader, Status } from '../components/ui'
import { kolomLabel, useData } from '../data'
import { fromInputDate, localToday, longDate, rupiah, toInputDate } from '../format'
import { useSchedule } from '../schedule'
import { useLoad } from '../useLoad'
import { bookView, kasSheets, periodLabel, type BookView, type MonthView, type Period } from '../kasBook'
import { workbook } from '../xlsx'

/**
 * Kas: the cash books. "Kas Kolom": each kolom's, following the sidebar's
 * kolom picker; "Kas BIPRA": each BIPRA category's (for the whole
 * congregation), following its BIPRA picker. Admins and the book's
 * treasurers (Bendahara) record cash in (mostly an ibadah's offering) and
 * cash out; the server decides who may read which book.
 */
export default function Kas() {
  const { user } = useAuth()
  const { kolom, bipraFilter } = useData()
  const [params, setParams] = useSearchParams()
  // a BIPRA-only user has no kolom books
  const onlyBipra = bipraOnly(user)
  const tab = onlyBipra || params.get('buku') === 'bipra' ? 'bipra' : 'kolom'
  return (
    <>
      {!onlyBipra && (
        <fieldset className="segmented kas-tabs no-print" aria-label="Buku kas">
          <button type="button" aria-pressed={tab === 'kolom'} onClick={() => setParams({}, { replace: true })}>
            Kas Kolom
          </button>
          <button
            type="button"
            aria-pressed={tab === 'bipra'}
            onClick={() => setParams({ buku: 'bipra' }, { replace: true })}
          >
            Kas BIPRA
          </button>
        </fieldset>
      )}
      {tab === 'bipra' ? (
        bipraFilter ? (
          <KasBookPage key={bipraFilter.id} book={{ kind: 'bipra', category: bipraFilter }} />
        ) : (
          <KasOverview bipra />
        )
      ) : kolom === null ? (
        <KasOverview bipra={false} />
      ) : (
        <KasBookPage key={kolom} book={{ kind: 'kolom', kolom }} />
      )}
    </>
  )
}

/** Which book a page shows: a kolom's, or a BIPRA category's. */
type Book = { kind: 'kolom'; kolom: number } | { kind: 'bipra'; category: BipraCategory }

function bookTitle(b: Book) {
  return b.kind === 'kolom' ? `Kas ${kolomLabel(b.kolom)}` : `Kas BIPRA ${b.category.name}`
}

function bookTarget(b: Book): KasTarget {
  return b.kind === 'kolom' ? { kolom: b.kolom } : { bipraId: b.category.id }
}

/** "kolom-3", "bipra-pemuda": for file names. */
function bookSlug(b: Book) {
  return b.kind === 'kolom'
    ? `kolom-${b.kolom}`
    : `bipra-${
        b.category.name
          .toLowerCase()
          .replace(/[^a-z0-9]+/g, '-')
          .replace(/^-|-$/g, '') || b.category.id
      }`
}

function managesBook(u: User | null, b: Book) {
  return b.kind === 'kolom' ? managesKas(u, b.kolom) : managesBipraKas(u, b.category.id)
}

const kolomSummaries = () => kasApi.summary(localToday().slice(0, 7))
const bipraSummaries = () => kasApi.summary(localToday().slice(0, 7), true)

/** No book picked: every kolom's (or BIPRA category's) balance, the ones the user may read. */
function KasOverview({ bipra }: { bipra: boolean }) {
  const { setKolom, setBipra } = useData()
  const { data, error, loading } = useLoad<KasSummary[]>(
    bipra ? 'bipra' : 'kolom',
    bipra ? bipraSummaries : kolomSummaries,
  )
  const total = (data ?? []).reduce((t, s) => ({ in: t.in + s.in, out: t.out + s.out }), { in: 0, out: 0 })
  const what = bipra ? 'kategori BIPRA' : 'kolom'
  return (
    <>
      <PageHeader
        title={bipra ? 'Kas BIPRA' : 'Kas Kolom'}
        subtitle={`Saldo kas setiap ${what} · pilih ${what} di menu samping atau di daftar untuk melihat atau mencatat kas`}
      />
      <Status loading={loading} error={error} empty={!!data && !data.length} />
      {data && data.length > 0 && (
        <>
          <div className="stats kas-stats">
            <KasTile label="Total kas masuk" value={total.in} />
            <KasTile label="Total kas keluar" value={total.out} />
            <KasTile label="Total saldo" value={total.in - total.out} />
          </div>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>{bipra ? 'Kategori' : 'Kolom'}</th>
                  <th className="num">Kas masuk</th>
                  <th className="num">Kas keluar</th>
                  <th className="num">Saldo</th>
                  <th className="num">Catatan</th>
                  <th>Terakhir</th>
                  <th>
                    <span className="sr-only">Aksi</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {data.map((s) => (
                  <tr key={s.bipraId ?? s.kolom}>
                    <td className="strong">{s.bipraId ? s.name : kolomLabel(s.kolom)}</td>
                    <td className="num">{rupiah(s.in)}</td>
                    <td className="num">{rupiah(s.out)}</td>
                    <td className={`num strong${s.in - s.out < 0 ? ' negative' : ''}`}>{rupiah(s.in - s.out)}</td>
                    <td className="num">{s.count}</td>
                    <td>{s.last ? longDate(s.last) : '–'}</td>
                    <td className="actions">
                      <button
                        className="btn small"
                        onClick={() => (s.bipraId ? setBipra(s.bipraId) : setKolom(s.kolom))}
                      >
                        Buka
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </>
  )
}

type Dialog =
  | { kind: 'add'; entryKind: KasKind; preset?: Preset }
  | { kind: 'edit' | 'delete'; entry: KasEntry }
  | null

/** What a new entry starts with: added under a heading already in the book. */
type Preset = { date: string; group: string }

/** One cash book for a month (or all of it), laid out as it is kept on paper. */
function KasBookPage({ book: which }: { book: Book }) {
  const { user } = useAuth()
  const { allServices, loading: scheduleLoading, error: scheduleError } = useSchedule()
  // keyed by the book (see Kas): which never changes here
  const [target] = useState(() => bookTarget(which))
  const loadBook = useCallback(() => kasApi.book(target), [target])
  const { data: book, error, status, loading, reload } = useLoad<KasBook>('book', loadBook)
  // without the schedule, a linked ibadah cannot be told from a deleted one
  const scheduleKnown = !scheduleLoading && !scheduleError
  const [period, setPeriod] = useState<Period>(() => localToday().slice(0, 7))
  const [dialog, setDialog] = useState<Dialog>(null)
  const canEdit = !!book?.canEdit && managesBook(user, which)
  const bipra = which.kind === 'bipra'
  const services = useMemo(() => new Map(allServices.map((s) => [s.id, s])), [allServices])

  const view = useMemo(() => (book ? bookView(book.entries, period) : null), [book, period])
  const done = async () => {
    reload()
    setDialog(null)
  }

  return (
    <>
      <PageHeader
        title={bookTitle(which)}
        subtitle={
          canEdit
            ? 'Catat kas masuk (mis. persembahan ibadah) dan kas keluar beserta keterangannya'
            : bipra
              ? 'Buku kas kategori BIPRA (seluruh jemaat)'
              : 'Buku kas kolom'
        }
      >
        {canEdit && (
          <>
            <button className="btn primary" onClick={() => setDialog({ kind: 'add', entryKind: 'in' })}>
              + Kas Masuk
            </button>
            <button className="btn" onClick={() => setDialog({ kind: 'add', entryKind: 'out' })}>
              + Kas Keluar
            </button>
          </>
        )}
      </PageHeader>

      <fieldset className="filters no-print">
        <label className="date-filter">
          <span>Bulan</span>
          <input
            type="month"
            value={period}
            disabled={!period}
            onChange={(e) => setPeriod(e.target.value || localToday().slice(0, 7))}
          />
        </label>
        <label className="check">
          <input
            type="checkbox"
            checked={!period}
            onChange={(e) => setPeriod(e.target.checked ? '' : localToday().slice(0, 7))}
          />
          Semua bulan
        </label>
        {book && view && (
          <>
            <button type="button" className="link" onClick={() => downloadXlsx(which, period, view, services)}>
              Unduh Excel
            </button>
            <button type="button" className="link" onClick={() => downloadCsv(which, period, view, services)}>
              Unduh CSV
            </button>
          </>
        )}
      </fieldset>

      {status === 403 ? (
        <p className="status">
          Anda tidak dapat melihat {bookTitle(which).replace('Kas', 'kas')}. Pilih {bipra ? 'kategori' : 'kolom'} Anda
          di menu samping.
        </p>
      ) : (
        <Status loading={loading} error={error} />
      )}
      {book && view && (
        <>
          <div className="stats kas-stats">
            {period && <KasTile label="Saldo awal" value={view.opening} note={`sebelum ${periodLabel(period)}`} />}
            <KasTile label="Kas masuk" value={view.in} note={periodLabel(period)} />
            <KasTile label="Kas keluar" value={view.out} note={periodLabel(period)} />
            <KasTile
              label={period ? 'Saldo akhir' : 'Saldo'}
              value={view.closing}
              note={period ? `akhir ${periodLabel(period)}` : undefined}
            />
          </div>
          {view.months.length ? (
            view.months.map((m) => (
              <section key={m.month} className="kas-month">
                {!period && <h3 className="subsection-title">{periodLabel(m.month)}</h3>}
                <MonthTable
                  month={m}
                  services={services}
                  scheduleKnown={scheduleKnown}
                  withKolom={bipra}
                  canEdit={canEdit}
                  onAdd={(entryKind, preset) => setDialog({ kind: 'add', entryKind, preset })}
                  onEdit={(entry) => setDialog({ kind: 'edit', entry })}
                  onDelete={(entry) => setDialog({ kind: 'delete', entry })}
                />
              </section>
            ))
          ) : (
            <p className="status">Belum ada catatan kas.</p>
          )}
        </>
      )}

      {dialog?.kind === 'add' && (
        <KasForm
          book={which}
          kind={dialog.entryKind}
          preset={dialog.preset}
          entries={book?.entries ?? []}
          onClose={() => setDialog(null)}
          onSaved={done}
        />
      )}
      {dialog?.kind === 'edit' && (
        <KasForm
          book={which}
          kind={dialog.entry.kind}
          entry={dialog.entry}
          entries={book?.entries ?? []}
          onClose={() => setDialog(null)}
          onSaved={done}
        />
      )}
      {dialog?.kind === 'delete' && (
        <ConfirmDelete
          title="Hapus Catatan Kas"
          onClose={() => setDialog(null)}
          message={
            <>
              Hapus {dialog.entry.kind === 'in' ? 'kas masuk' : 'kas keluar'} <b>{rupiah(dialog.entry.amount)}</b>{' '}
              tanggal {longDate(dialog.entry.date)}?
            </>
          }
          onConfirm={async () => {
            await kasApi.remove(dialog.entry.id)
            await done()
          }}
        />
      )}
    </>
  )
}

/**
 * A month of the book like the paper one: No, Tanggal, Uraian, Penerimaan,
 * Pengeluaran; entries of a day under the same heading as one block (the
 * date and the heading once), then Jumlah, Saldo Bulan Lalu and Saldo.
 */
function MonthTable({
  month: m,
  services,
  scheduleKnown,
  withKolom,
  canEdit,
  onAdd,
  onEdit,
  onDelete,
}: {
  month: MonthView
  services: Map<string, Service>
  scheduleKnown: boolean
  withKolom: boolean
  canEdit: boolean
  onAdd: (kind: KasKind, preset: Preset) => void
  onEdit: (e: KasEntry) => void
  onDelete: (e: KasEntry) => void
}) {
  const cols = canEdit ? 6 : 5
  return (
    <div className="table-wrap">
      <table className="kas-table">
        <thead>
          <tr>
            <th>No</th>
            <th>Tanggal</th>
            <th>Uraian</th>
            <th className="num">Penerimaan</th>
            <th className="num">Pengeluaran</th>
            {canEdit && (
              <th className="no-print">
                <span className="sr-only">Aksi</span>
              </th>
            )}
          </tr>
        </thead>
        <tbody>
          {m.lines.length === 0 && (
            <tr>
              <td colSpan={cols} className="muted">
                Belum ada catatan kas pada {periodLabel(m.month)}.
              </td>
            </tr>
          )}
          {m.lines.map((l) =>
            l.kind === 'head' ? (
              <tr key={`${l.entry.id}-${l.text}`} className={`kas-head${l.first ? ' block-start' : ''}`}>
                <Blank />
                <td className="nowrap">{l.date && longDate(l.date)}</td>
                <td className="strong">{l.text}</td>
                <Blank />
                <Blank />
                {canEdit && (
                  <td className="actions no-print">
                    {l.last && (
                      <button
                        className="link"
                        title="Tambah baris di bawah judul ini"
                        onClick={() => onAdd(l.entry.kind, { date: toInputDate(l.entry.date), group: l.entry.group })}
                      >
                        + Baris
                      </button>
                    )}
                  </td>
                )}
              </tr>
            ) : (
              <tr
                key={l.entry.id}
                className={l.first ? 'block-start' : undefined}
                title={`dicatat ${l.entry.createdBy}${l.entry.updatedBy ? ` · diubah ${l.entry.updatedBy}` : ''}`}
              >
                <td className="nowrap">{l.entry.ref}</td>
                <td className="nowrap">{l.date && longDate(l.date)}</td>
                <td className={l.entry.group ? 'kas-item' : undefined}>
                  <EntryText
                    entry={l.entry}
                    service={l.entry.serviceId ? services.get(l.entry.serviceId) : undefined}
                    scheduleKnown={scheduleKnown}
                    withKolom={withKolom}
                  />
                </td>
                <td className="num">{l.entry.kind === 'in' ? rupiah(l.entry.amount) : ''}</td>
                <td className="num">{l.entry.kind === 'out' ? rupiah(l.entry.amount) : ''}</td>
                {canEdit && (
                  <td className="actions no-print">
                    <button className="link" onClick={() => onEdit(l.entry)}>
                      Ubah
                    </button>
                    <button className="link danger" onClick={() => onDelete(l.entry)}>
                      Hapus
                    </button>
                  </td>
                )}
              </tr>
            ),
          )}
        </tbody>
        <tfoot>
          <tr className="block-start">
            <Blank />
            <Blank />
            <td className="strong">Jumlah</td>
            <td className="num strong">{rupiah(m.in)}</td>
            <td className="num strong">{rupiah(m.out)}</td>
            {canEdit && <Blank className="no-print" />}
          </tr>
          <tr>
            <Blank />
            <Blank />
            <td className="strong">Saldo Bulan Lalu</td>
            <td className={`num${m.opening < 0 ? ' negative' : ''}`}>{rupiah(m.opening)}</td>
            <Blank />
            {canEdit && <Blank className="no-print" />}
          </tr>
          <tr>
            <Blank />
            <Blank />
            <td className="strong">Saldo</td>
            <td className={`num strong${m.closing < 0 ? ' negative' : ''}`}>{rupiah(m.closing)}</td>
            <Blank />
            {canEdit && <Blank className="no-print" />}
          </tr>
        </tfoot>
      </table>
    </div>
  )
}

/** An empty cell of the book (no number, no date on this line). */
function Blank({ className }: { className?: string }) {
  return <td className={className} aria-hidden="true">{''}</td>
}

/** The description, or the ibadah (its current name, or the one saved if it was deleted) the cash is from or for. */
function EntryText({
  entry: e,
  service,
  scheduleKnown,
  withKolom,
}: {
  entry: KasEntry
  service?: Service
  scheduleKnown: boolean
  withKolom: boolean
}) {
  const ibadah = service ? serviceName(service, withKolom) : e.serviceLabel
  const gone = !service && !!e.serviceId && scheduleKnown && <span className="muted"> (jadwal sudah dihapus)</span>
  if (!e.description)
    return (
      <>
        {ibadah}
        {gone}
      </>
    )
  return (
    <>
      {e.description}
      {ibadah && (
        <span className="muted small block">
          {e.kind === 'in' ? 'Dari ' : 'Untuk '}
          {ibadah}
          {gone}
        </span>
      )}
    </>
  )
}

/** "Ibadah Kolom · Kel. Umboh · 3 November 2026" (withKolom: "Ibadah Pemuda · Kolom 3 · …", for a BIPRA book) */
function serviceName(s: Service, withKolom = false) {
  return [
    `Ibadah ${s.typeName}`,
    withKolom && kolomLabel(s.kolom || null),
    s.host && `Kel. ${s.host}`,
    longDate(s.date),
  ]
    .filter(Boolean)
    .join(' · ')
}

/** The Uraian of an entry as plain text: its description, the ibadah, or both. */
function entryText(e: KasEntry, services: Map<string, Service>, withKolom: boolean) {
  const s = e.serviceId ? services.get(e.serviceId) : undefined
  const ibadah = s ? serviceName(s, withKolom) : e.serviceLabel
  return [e.description, ibadah].filter(Boolean).join(' · ')
}

function exportName(book: Book, period: Period) {
  return `kas-${bookSlug(book)}${period ? `-${period}` : ''}`
}

/** Saves blob as a download named name. */
function save(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = name
  a.click()
  // later: revoking at once can cancel the download in some browsers
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

/**
 * A CSV cell, quoted. Text that a spreadsheet would run as a formula
 * (=, +, -, @, tab, CR first) gets a leading apostrophe: a description is
 * typed by users, the file is opened by others.
 */
function cell(v: string | number | null) {
  const s = typeof v === 'string' && /^[=+\-@\t\r]/.test(v) ? `'${v}` : String(v ?? '')
  return `"${s.replaceAll('"', '""')}"`
}

const CSV_HEADER = ['No', 'Tanggal', 'Jenis', 'Judul', 'Uraian', 'Masuk', 'Keluar', 'Saldo', 'Dicatat oleh']

/** The book as a CSV table: one line per entry (in the book's order), with the running balance. */
function downloadCsv(book: Book, period: Period, view: BookView, services: Map<string, Service>) {
  const out = [CSV_HEADER.map(cell).join(';')]
  const line = (row: (string | number | null)[]) => out.push(row.map(cell).join(';'))
  if (period) line(['', '', '', '', 'Saldo awal', null, null, view.opening, ''])
  let balance = view.opening
  for (const m of view.months) {
    for (const l of m.lines) {
      if (l.kind !== 'entry') continue
      const e = l.entry
      balance += e.kind === 'in' ? e.amount : -e.amount
      line([
        e.ref,
        toInputDate(e.date),
        e.kind === 'in' ? 'Masuk' : 'Keluar',
        e.group.replaceAll('\n', ' · '),
        entryText(e, services, book.kind === 'bipra'),
        e.kind === 'in' ? e.amount : null,
        e.kind === 'out' ? e.amount : null,
        balance,
        e.createdBy,
      ])
    }
  }
  // a BOM so spreadsheet apps read it as UTF-8
  save(new Blob(['﻿' + out.join('\r\n')], { type: 'text/csv;charset=utf-8' }), `${exportName(book, period)}.csv`)
}

/** The book as an Excel file laid out like the paper kas book (see kasSheets). */
function downloadXlsx(book: Book, period: Period, view: BookView, services: Map<string, Service>) {
  const sheets = kasSheets(bookTitle(book), view, (e) => entryText(e, services, book.kind === 'bipra'))
  save(workbook(sheets), `${exportName(book, period)}.xlsx`)
}

/** Adds or changes an entry: cash in (from an ibadah or another source) or cash out. */
function KasForm({
  book,
  kind: kind0,
  entry,
  preset,
  entries,
  onClose,
  onSaved,
}: {
  book: Book
  kind: KasKind
  entry?: KasEntry
  preset?: Preset // a new line under a heading already in the book
  entries: KasEntry[] // the book's, for the headings already used
  onClose: () => void
  onSaved: () => Promise<void>
}) {
  const { allServices, types, loading: scheduleLoading, error: scheduleError } = useSchedule()
  const [kind, setKind] = useState<KasKind>(kind0)
  const [date, setDate] = useState(entry ? toInputDate(entry.date) : (preset?.date ?? localToday()))
  const [amount, setAmount] = useState(entry ? String(entry.amount) : '')
  const [fromService, setFromService] = useState(entry ? !!entry.serviceId : !preset && kind0 === 'in')
  const [serviceId, setServiceId] = useState(entry?.serviceId ?? '')
  const [description, setDescription] = useState(entry?.description ?? '')
  const [group, setGroup] = useState(entry?.group ?? preset?.group ?? '')
  const [ref, setRef] = useState(entry?.ref ?? '')
  // the headings already used on that day (to put this line under one of them)
  const dayGroups = useMemo(
    () => [...new Set(entries.filter((e) => toInputDate(e.date) === date && e.group).map((e) => e.group))],
    [entries, date],
  )

  // the book's ibadah (a kolom's; for a category, those of the jenis linked
  // to it in every kolom), the latest first (the ones still to come after
  // those already held)
  const today = localToday()
  const choices = useMemo(() => {
    const linked = new Set(
      book.kind === 'bipra' ? types.filter((t) => t.bipraId === book.category.id).map((t) => t.id) : [],
    )
    const own = allServices.filter((s) => (book.kind === 'kolom' ? s.kolom === book.kolom : linked.has(s.typeId)))
    const held = own.filter((s) => toInputDate(s.date) <= today).toSorted((a, b) => b.date.localeCompare(a.date))
    const coming = own.filter((s) => toInputDate(s.date) > today).toSorted((a, b) => a.date.localeCompare(b.date))
    return { held, coming }
  }, [allServices, types, book, today])
  const withKolom = book.kind === 'bipra'
  // linked to an ibadah not in the schedule: deleted (or the schedule is not loaded: keep it selectable)
  const linkedMissing = !!entry?.serviceId && !allServices.some((s) => s.id === entry.serviceId)
  const missingNote = scheduleLoading || scheduleError ? '' : ' (jadwal sudah dihapus)'

  const what = kind === 'in' ? 'Sumber kas' : 'Digunakan untuk'
  return (
    <Modal title={entry ? 'Ubah Catatan Kas' : kind === 'in' ? 'Kas Masuk' : 'Kas Keluar'} onClose={onClose}>
      <FormShell
        onCancel={onClose}
        onSubmit={async () => {
          const n = Number(amount)
          if (!n) throw new Error('Isi jumlah lebih dari 0')
          if (fromService && !serviceId) throw new Error('Pilih ibadahnya')
          if (!fromService && !description.trim())
            throw new Error(kind === 'in' ? 'Tulis keterangan sumber kas' : 'Tulis keterangan penggunaan kas')
          const input = {
            ...bookTarget(book),
            kind,
            date: fromInputDate(date) ?? '',
            amount: n,
            serviceId: fromService ? serviceId : '',
            description,
            group,
            ref,
          }
          if (entry) await kasApi.update(entry.id, input)
          else await kasApi.create(input)
          await onSaved()
        }}
      >
        <fieldset className="wide segmented" aria-label="Jenis">
          <button type="button" aria-pressed={kind === 'in'} onClick={() => setKind('in')}>
            Kas masuk
          </button>
          <button type="button" aria-pressed={kind === 'out'} onClick={() => setKind('out')}>
            Kas keluar
          </button>
        </fieldset>
        <Field label="Tanggal">
          <input type="date" required value={date} onChange={(e) => setDate(e.target.value)} />
        </Field>
        <Field label="Jumlah (Rp)">
          <input
            inputMode="numeric"
            required
            placeholder="0"
            value={amount ? Number(amount).toLocaleString('id-ID') : ''}
            onChange={(e) => setAmount(e.target.value.replace(/\D/g, '').replace(/^0+/, '').slice(0, 13))}
          />
        </Field>
        <Field label={what} wide>
          <select
            value={fromService ? 'ibadah' : 'other'}
            onChange={(e) => setFromService(e.target.value === 'ibadah')}
          >
            <option value="ibadah">
              {kind === 'in' ? 'Ibadah (mis. persembahan)' : 'Ibadah (mis. keperluan ibadah)'}
            </option>
            <option value="other">Lainnya (tulis di keterangan)</option>
          </select>
        </Field>
        {fromService && (
          <Field label="Ibadah" wide>
            <select
              required
              value={serviceId}
              onChange={(e) => {
                setServiceId(e.target.value)
                // the cash is usually counted on the day of the ibadah
                const s = allServices.find((x) => x.id === e.target.value)
                if (s && !entry) setDate(toInputDate(s.date))
              }}
            >
              <option value="">
                — pilih ibadah {book.kind === 'kolom' ? kolomLabel(book.kolom) : book.category.name} —
              </option>
              {linkedMissing && (
                <option value={entry.serviceId!}>
                  {entry.serviceLabel}
                  {missingNote}
                </option>
              )}
              {choices.held.length > 0 && (
                <optgroup label="Sudah berlangsung">
                  {choices.held.map((s) => (
                    <option key={s.id} value={s.id}>
                      {serviceName(s, withKolom)}
                    </option>
                  ))}
                </optgroup>
              )}
              {choices.coming.length > 0 && (
                <optgroup label="Akan datang">
                  {choices.coming.map((s) => (
                    <option key={s.id} value={s.id}>
                      {serviceName(s, withKolom)}
                    </option>
                  ))}
                </optgroup>
              )}
            </select>
          </Field>
        )}
        <Field label="Judul (opsional)" wide>
          <textarea
            rows={2}
            maxLength={200}
            value={group}
            placeholder={'mis. Setoran derma — atau dua baris:\nDerma ibadah minggu 1\nKel. …'}
            onChange={(e) => setGroup(e.target.value)}
          />
          <span className="muted small">
            Baris di atas catatan ini di buku kas. Catatan di tanggal yang sama dengan judul yang sama tampil bersama
            di bawahnya (mis. Pundi 1, Pundi 2).
          </span>
        </Field>
        {dayGroups.length > 0 && (
          <Field label="Judul yang sudah ada di tanggal ini" wide>
            <select value={dayGroups.includes(group) ? group : ''} onChange={(e) => setGroup(e.target.value)}>
              <option value="">— pilih untuk memakai judul yang sama —</option>
              {dayGroups.map((g) => (
                <option key={g} value={g}>
                  {g.replaceAll('\n', ' · ')}
                </option>
              ))}
            </select>
          </Field>
        )}
        <Field label="No. bukti (opsional)">
          <input maxLength={20} value={ref} placeholder="mis. kwt, nota 1" onChange={(e) => setRef(e.target.value)} />
        </Field>
        <Field label={fromService ? 'Keterangan (opsional)' : 'Keterangan'} wide>
          <textarea
            rows={2}
            maxLength={300}
            required={!fromService}
            value={description}
            placeholder={
              group
                ? 'mis. Pundi 1, Pastori, ibadah kolom 14 nov'
                : kind === 'in'
                  ? 'mis. Persembahan syukur, sumbangan Kel. …, iuran …'
                  : 'mis. Konsumsi ibadah, bantuan duka Kel. …, alat tulis …'
            }
            onChange={(e) => setDescription(e.target.value)}
          />
        </Field>
      </FormShell>
    </Modal>
  )
}
