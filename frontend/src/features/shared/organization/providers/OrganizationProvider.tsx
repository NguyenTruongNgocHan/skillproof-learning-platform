import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { permits, type Permission, type Scope } from "../types/permissions"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { organizationApi } from "@/features/shared/organization/api/organizationApi"
import type { Authority, Organization } from "@/features/shared/organization/types/organization.types"
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react"
import { useBlocker } from "react-router-dom"
import { selectOrganizations } from "../utils/organizationSelection"

interface State {
  all: Organization[]
  organization: Organization | null
  permissions: Permission[]
  grants: Authority[]
  loading: boolean
  error: string | null
  accountId: string | null
}
interface Context extends State {
  can: (action: string, scope?: Scope, resource?: string) => boolean
  hasAny: (action: string) => boolean
  isOwner: boolean
  organizations: Organization[]
  pending: Organization | null
  owned: Organization | null
  refresh: () => Promise<void>
  select: (id: string) => void
  setDirty: (key: string, dirty: boolean) => void
  confirmDiscard: (message?: string) => boolean
}
const Store = createContext<Context | null>(null)
const empty: State = {
  all: [],
  organization: null,
  permissions: [],
  grants: [],
  loading: true,
  error: null,
  accountId: null,
}
const authorities: Authority[] = [
  "MANAGE_PROFILE",
  "MANAGE_MEMBERS",
  "MANAGE_CONTENT",
  "ISSUE_CERTIFICATES",
  "VIEW_ANALYTICS",
  "MANAGE_PRICING",
  "MANAGE_FEEDBACK",
  "GRADE_ASSIGNMENTS",
]
export function OrganizationProvider({ children }: { children: ReactNode }) {
  useUiLocale()

  const { user } = useAuth()
  const accountId = user?.id ?? null
  const role = user?.role
  const [state, setState] = useState<State>(empty)
  const generation = useRef(0)
  const dirty = useRef(new Set<string>())
  const account = useRef(user?.id)
  account.current = user?.id
  const key = user ? `skillproof.organizer.organization.${user.id}` : ""
  const load = useCallback(
    async (selected?: string) => {
      const request = ++generation.current
      if (!accountId || role !== "ORGANIZER") {
        dirty.current.clear()
        setState({ ...empty, loading: false, accountId })
        return
      }
      setState((previous) => ({
        ...previous,
        loading: true,
        error: null,
        accountId,
      }))
      try {
        const all = await organizationApi.memberships()
        let saved = selected ?? null
        try {
          saved ??= localStorage.getItem(key)
        } catch {
          /* Browser storage may be unavailable. */
        }
        const { selected: organization } = selectOrganizations(all, accountId, saved)
        // The current backend has no endpoint for reading a member's effective grants.
        // Owners are known from the organization record; do not call the removed legacy
        // /organizations/{id}/permissions endpoint or infer member grants.
        const isSelectedOwner = organization?.ownerUserId === accountId
        const ownerActions = ["COURSE_VIEW", "COURSE_CREATE", "COURSE_EDIT", "COURSE_PUBLISH", "PRICING_MANAGE", "ACCESS_MANAGE", "ASSIGNMENT_GRADE", "CERTIFICATE_ISSUE", "CERTIFICATE_REVOKE", "LIBRARY_EDIT", "LIBRARY_PUBLISH", "VIEW_AUDIT", "VIEW_ANALYTICS", "TALENT_DISCOVER", "TALENT_CONTACT", "BATTLE_POOL_MANAGE", "QUESTION_EDIT", "BANK_VIEW"]
        const permissions: Permission[] = isSelectedOwner ? ownerActions.map((action) => ({ action, active: true })) : []
        if (request !== generation.current || account.current !== accountId) return
        try {
          if (organization) localStorage.setItem(key, organization.id)
          else localStorage.removeItem(key)
        } catch {
          /* Selection remains available in memory. */
        }
        setState({
          all,
          organization,
          permissions,
          grants: [
            ...new Set<Authority>([
              ...(isSelectedOwner ? authorities : []),
            ]),
          ],
          loading: false,
          error: null,
          accountId,
        })
      } catch (e) {
        if (request === generation.current && account.current === accountId)
          setState({
            ...empty,
            loading: false,
            accountId,
            error: e instanceof Error ? e.message : "Unable to load organizations.",
          })
      }
    },
    [accountId, role, key],
  )
  const refresh = useCallback(async () => {
    if (
      dirty.current.size &&
      !window.confirm(tr("Discard unsaved changes and refresh organization data?"))
    )
      return
    dirty.current.clear()
    await load()
  }, [load])
  useEffect(() => {
    dirty.current.clear()
    setState(empty)
    void load()
    return () => {
      generation.current += 1 // Invalidate asynchronous requests from this account lifecycle.
    }
  }, [load])
  const select = useCallback(
    (id: string) => {
      if (id === state.organization?.id) return
      if (
        dirty.current.size &&
        !window.confirm(tr("Discard unsaved changes and switch organization?"))
      )
        return
      dirty.current.clear()
      void load(id)
    },
    [load, state.organization?.id],
  )
  const setDirty = useCallback((id: string, value: boolean) => {
    if (value) dirty.current.add(id)
    else dirty.current.delete(id)
  }, [])
  useEffect(() => {
    const before = (e: BeforeUnloadEvent) => {
      if (dirty.current.size) {
        e.preventDefault()
        e.returnValue = ""
      }
    }
    window.addEventListener("beforeunload", before)
    return () => {
      window.removeEventListener("beforeunload", before)
    }
  }, [])
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      dirty.current.size > 0 &&
      currentLocation.pathname + currentLocation.search !==
        nextLocation.pathname + nextLocation.search,
  )
  useEffect(() => {
    if (blocker.state !== "blocked") return
    if (window.confirm(tr("Discard unsaved changes and leave this page?"))) {
      dirty.current.clear()
      blocker.proceed()
    } else blocker.reset()
  }, [blocker])
  const current = state.accountId === (user?.id ?? null) ? state : empty
  const confirmDiscard = useCallback((message = "Discard unsaved changes?") => {
    if (dirty.current.size && !window.confirm(message)) return false
    dirty.current.clear()
    return true
  }, [])
  const value = useMemo(
    () => ({
      ...current,
      can: (action: string, scope: Scope = "ORGANIZATION", resource?: string) =>
        permits(current.permissions, action, scope, resource),
      hasAny: (action: string) => current.permissions.some((permission) => permission.active && permission.action === action),
      isOwner: current.organization?.ownerUserId === user?.id,
      organizations: current.all.filter((o) => o.status === "APPROVED" || o.status === "SUSPENDED"),
      owned: current.all.find((o) => o.ownerUserId === user?.id) ?? null,
      pending:
        current.all.find((o) => o.ownerUserId === user?.id && o.status !== "APPROVED") ?? null,
      refresh,
      select,
      setDirty,
      confirmDiscard,
    }),
    [current, user?.id, refresh, select, setDirty, confirmDiscard],
  )
  return <Store.Provider value={value}>{children}</Store.Provider>
}
export function useOrganizationContext() {
  const value = useContext(Store)
  if (!value) throw new Error(tr("OrganizationProvider is required"))
  return value
}
