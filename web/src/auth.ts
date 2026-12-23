import { browserSupportsWebAuthn, startAuthentication, startRegistration, WebAuthnError } from '@simplewebauthn/browser'
import { createContext, useContext, useMemo } from 'react'
import { authApi, type BipraCategory, type Grant, type Role, type Roles, type Service, type User, type WorshipType } from './api'
import { useData } from './data'

export type Auth = {
  user: User | null
  loading: boolean
  /** replace the signed-in user (after login, change, passkey edits) */
  setUser: (u: User | null) => void
  refresh: () => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}

export const ROLE_LABELS: Record<Role, string> = {
  admin: 'Admin',
  user: 'Pengguna',
  scoped: 'Pengguna – kelola kolom/BIPRA',
  viewer: 'Pengguna – hanya lihat',
  treasurer: 'Bendahara',
}

/** All of a user's roles. They add up, but each keeps its own koloms and categories. */
export function rolesOf(u: Roles | null): Grant[] {
  return u ? [{ role: u.role, koloms: u.koloms, bipraIds: u.bipraIds }, ...(u.moreRoles ?? [])] : []
}

function hasRole(u: Roles | null, role: Role) {
  return rolesOf(u).some((g) => g.role === role)
}

export function isAdminUser(u: Roles | null) {
  return hasRole(u, 'admin')
}

/** Whether role is limited to some koloms and/or BIPRA categories. */
export function hasScope(role: Role) {
  return role === 'scoped' || role === 'viewer' || role === 'treasurer'
}

/** The koloms of the user's roles (of one role, if given), sorted. */
export function ownKoloms(u: Roles | null, role?: Role): number[] {
  const ks = rolesOf(u).flatMap((g) => (hasScope(g.role) && (!role || g.role === role) ? (g.koloms ?? []) : []))
  return [...new Set(ks)].toSorted((a, b) => a - b)
}

/** The ids of the BIPRA categories of the user's roles (of one role, if given). */
export function ownBipraIds(u: Roles | null, role?: Role): string[] {
  const ids = rolesOf(u).flatMap((g) => (hasScope(g.role) && (!role || g.role === role) ? (g.bipraIds ?? []) : []))
  return [...new Set(ids)]
}

/** Whether u may add, change and remove the kas of kolom k: admins, and that kolom's treasurers. */
export function managesKas(u: Roles | null, k: number) {
  return hasRole(u, 'admin') || ownKoloms(u, 'treasurer').includes(k)
}

/** Whether u may add, change and remove the kas of BIPRA category id: admins, and that category's treasurers. */
export function managesBipraKas(u: Roles | null, id: string) {
  return hasRole(u, 'admin') || ownBipraIds(u, 'treasurer').includes(id)
}

/** Whether u sees the whole congregation's data: admins, regular users, and viewers with no choices. */
function seesAll(u: Roles | null) {
  return managesAll(u) || rolesOf(u).some((g) => g.role === 'viewer' && !g.koloms?.length && !g.bipraIds?.length)
}

/**
 * A user whose roles are all limited to some koloms and/or BIPRA categories.
 * Their data is their koloms' plus their categories' members (in every
 * kolom), of all their roles together; see DataProvider.
 */
export function limited(u: Roles | null) {
  return !seesAll(u) && (ownKoloms(u).length > 0 || ownBipraIds(u).length > 0)
}

/**
 * A limited user with BIPRA categories and no koloms: they see only their
 * categories' members and services, and no family pages.
 */
export function bipraOnly(u: Roles | null) {
  return limited(u) && !ownKoloms(u).length
}

/** "Admin", "Pengguna", "Kelola Kolom 3 · BIPRA Pemuda, Remaja", "Lihat Kolom 3", "Hanya lihat", "Bendahara Kolom 3" */
export function grantLabel(g: Grant, categories: BipraCategory[] = []) {
  if (!hasScope(g.role)) return ROLE_LABELS[g.role]
  const parts: string[] = []
  if (g.koloms?.length) parts.push(`Kolom ${g.koloms.join(', ')}`)
  const ids = g.bipraIds ?? []
  if (ids.length) {
    const names = categories.filter((c) => ids.includes(c.id)).map((c) => c.name)
    parts.push(`BIPRA ${names.join(', ')}`.trim())
  }
  if (g.role === 'viewer') return parts.length ? `Lihat ${parts.join(' · ')}` : 'Hanya lihat'
  if (g.role === 'treasurer') return `Bendahara ${parts.join(' · ')}`.trim()
  return parts.length ? `Kelola ${parts.join(' · ')}` : ROLE_LABELS.scoped
}

/** Every role: "Kelola Kolom 3 + Bendahara Kolom 5" */
export function roleLabel(u: Roles, categories: BipraCategory[] = []) {
  return rolesOf(u)
    .map((g) => grantLabel(g, categories))
    .join(' + ')
}

/**
 * The BIPRA categories of a BIPRA-only user (see bipraOnly), else null. Their
 * pages show only these categories' members and services.
 */
export function useBipraScope(): BipraCategory[] | null {
  const { user } = useAuth()
  const { categories } = useData()
  const ids = bipraOnly(user) ? ownBipraIds(user).join(',') : ''
  // the same array while nothing changes (callers memoize on it)
  return useMemo(() => (ids ? categories.filter((c) => ids.split(',').includes(c.id)) : null), [ids, categories])
}

/**
 * Whether u may change service s (the server decides the same way): every
 * service of their koloms, and their categories' services in every kolom.
 */
export function managesService(u: User | null, s: Pick<Service, 'kolom' | 'typeId'>, types: WorshipType[]) {
  if (!u || u.mustChangePassword) return false
  if (s.kolom > 0 && managesKolom(u, s.kolom)) return true
  if (managesAll(u)) return true
  return managesType(u, types.find((x) => x.id === s.typeId))
}

/** Whether a scoped user may change services of jenis t in every kolom (linked to one of their categories). */
export function managesType(u: User | null, t: Pick<WorshipType, 'bipraId'> | undefined) {
  return !!t?.bipraId && ownBipraIds(u, 'scoped').includes(t.bipraId)
}

/** Admins and regular users change every kolom's data, the koloms and the jenis ibadah. */
export function managesAll(u: Roles | null) {
  return hasRole(u, 'admin') || hasRole(u, 'user')
}

/** Whether u may change the data of kolom k (families, members, every service there); a scoped user only their own. */
export function managesKolom(u: User | null, k: number) {
  return managesAll(u) || ownKoloms(u, 'scoped').includes(k)
}

/**
 * Whether the loaded data is the full (signed-in) view, as reported by the
 * server — never guessed from the sign-in state, which can be stale. A
 * limited user's data is narrowed to what the server sends them in full
 * (their koloms and their categories' members; see DataProvider).
 */
export function useFullView() {
  const { view } = useData()
  const { user } = useAuth()
  if (view !== 'full') return false
  return seesAll(user) || limited(user)
}

/**
 * Data can be changed only when signed in AND the loaded data is the full
 * view, so an edit form is never filled from redacted (blank) fields. A
 * scoped user changes families and members while viewing one of their koloms
 * (or all of their data, if it is only of koloms they manage).
 */
export function useCanEdit() {
  const { user } = useAuth()
  const { kolom } = useData()
  const full = useFullView()
  if (!user || user.mustChangePassword || !full) return false
  if (managesAll(user)) return true
  if (kolom !== null) return managesKolom(user, kolom)
  return limited(user) && !ownBipraIds(user).length && ownKoloms(user).every((k) => managesKolom(user, k))
}

/** Whether the user may add services at all (each one is then checked with managesService). */
export function useCanAddServices() {
  const { user } = useAuth()
  const full = useFullView()
  if (!user || user.mustChangePassword) return false
  if (ownBipraIds(user, 'scoped').length) return true
  return full && (managesAll(user) || ownKoloms(user, 'scoped').length > 0)
}

/** Passkeys need WebAuthn and a secure context (HTTPS or localhost). */
export function passkeysSupported() {
  return window.isSecureContext && browserSupportsWebAuthn()
}

export async function signInWithPasskey(): Promise<User> {
  const { publicKey } = await authApi.passkeyLoginBegin()
  const cred = await startAuthentication({ optionsJSON: publicKey })
  return authApi.passkeyLoginFinish(cred)
}

export async function registerPasskey(name: string): Promise<User> {
  const { publicKey } = await authApi.passkeyRegisterBegin()
  const cred = await startRegistration({ optionsJSON: publicKey })
  return authApi.passkeyRegisterFinish(name, cred)
}

/** Human message for WebAuthn errors; null when the user simply cancelled. */
export function passkeyError(e: unknown): string | null {
  if (e instanceof WebAuthnError) {
    if (e.code === 'ERROR_AUTHENTICATOR_PREVIOUSLY_REGISTERED') return 'Passkey untuk perangkat ini sudah terdaftar.'
    if (e.code === 'ERROR_CEREMONY_ABORTED') return null
  }
  if (e instanceof Error && (e.name === 'NotAllowedError' || e.name === 'AbortError')) return null
  return e instanceof Error ? e.message : 'Passkey gagal'
}
