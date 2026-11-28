import { date, t as tr, useLocale as useUiLocale } from "@/locales/index"
import { operationsApi } from "@/features/shared/operations/api/operationsApi"
import type { Notice } from "@/features/shared/operations/types/operations.types"
import { notificationCategoryLabel, notificationHref, notificationMessage } from "@/features/shared/operations/utils/notificationPresentation"
import { apiClient } from "@/api/client/apiClient"
import { Bell, Check, ExternalLink } from "lucide-react"
import { useCallback, useEffect, useRef, useState } from "react"
import { Link } from "react-router-dom"
import "./notification-center.css"

export function NotificationButton({ allTo = "/app/notifications" }: { allTo?: string }) {
  useUiLocale()
  const [count, setCount] = useState<number | null>(null)
  const [items, setItems] = useState<Notice[]>([])
  const [open, setOpen] = useState(false)
  const [loading, setLoading] = useState(false)
  const [loadError, setLoadError] = useState(false)
  const root = useRef<HTMLDivElement>(null)
  const load = useCallback(async () => {
    try {
      const result = await operationsApi.notices(0)
      setItems(result.content)
      setCount(result.unreadCount ?? result.content.filter((notice) => !notice.readAt).length)
      setLoadError(false)
      return result.content
    } catch {
      setLoadError(true)
      return null
    }
  }, [])
  useEffect(() => {
    void load()
    const timer = window.setInterval(() => void load(), 120_000)
    return () => window.clearInterval(timer)
  }, [load])
  useEffect(() => {
    let disposed = false
    let socket: WebSocket | null = null
    let retryTimer: number | undefined
    let retryDelay = 1000

    async function connect() {
      try {
        const ticket = await apiClient.post<{ ticket: string; path: string }>("/realtime/ticket")
        if (disposed) return
        const apiOrigin = new URL(import.meta.env.VITE_API_URL ?? "http://localhost:8080/api/v1").origin
        const url = new URL(import.meta.env.VITE_REALTIME_WS_URL ?? ticket.path, apiOrigin.replace(/^http/, "ws"))
        url.searchParams.set("ticket", ticket.ticket)
        socket = new WebSocket(url)
        socket.onopen = () => { retryDelay = 1000 }
        socket.onmessage = (event) => {
          try {
            const frame = JSON.parse(String(event.data)) as { type?: string }
            if (frame.type === "notification.created") void load()
          } catch { /* Ignore malformed realtime frames; HTTP refresh remains available. */ }
        }
        socket.onclose = () => scheduleReconnect()
        socket.onerror = () => socket?.close()
      } catch {
        scheduleReconnect()
      }
    }

    function scheduleReconnect() {
      if (disposed || retryTimer !== undefined) return
      retryTimer = window.setTimeout(() => {
        retryTimer = undefined
        retryDelay = Math.min(retryDelay * 2, 30_000)
        void connect()
      }, retryDelay)
    }

    void connect()
    return () => {
      disposed = true
      if (retryTimer !== undefined) window.clearTimeout(retryTimer)
      socket?.close()
    }
  }, [load])
  useEffect(() => {
    if (!open) return
    let active = true
    setLoading(true)
    operationsApi.notices(0).then((result) => {
      if (active) { setItems(result.content); setCount(result.unreadCount ?? result.content.filter((notice) => !notice.readAt).length); setLoadError(false) }
    }).catch(() => { if (active) setLoadError(true) }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [open])
  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => event.key === "Escape" && setOpen(false)
    const onPointerDown = (event: PointerEvent) => { if (!root.current?.contains(event.target as Node)) setOpen(false) }
    window.addEventListener("keydown", onKeyDown); window.addEventListener("pointerdown", onPointerDown)
    return () => { window.removeEventListener("keydown", onKeyDown); window.removeEventListener("pointerdown", onPointerDown) }
  }, [open])
  async function markRead(notice: Notice) {
    if (notice.readAt) return
    try {
      await operationsApi.read(notice.id)
      setItems((current) => current.map((item) => item.id === notice.id ? { ...item, readAt: new Date().toISOString() } : item))
      setCount((current) => current === null ? current : Math.max(0, current - 1))
    } catch { /* Keep the notice unread if the backend rejects the update. */ }
  }
  return <div className="sp-notification-center" ref={root}>
    <button className="sp-notification-trigger" type="button" aria-label={count ? tr("Notifications, {count} unread", { count }) : tr("Notifications")} aria-haspopup="dialog" aria-expanded={open} onClick={() => setOpen((current) => !current)}>
      <Bell size={18} />{Boolean(count) && <span className="sp-notification-badge">{count! > 99 ? "99+" : count}</span>}
    </button>
    {open && <section className="sp-notification-popover" role="dialog" aria-label={tr("Notifications")}>
      <header><div><strong>{tr("Notifications")}</strong><span>{tr("{count} unread", { count: count ?? 0 })}</span></div><button type="button" onClick={() => setOpen(false)} aria-label={tr("Close")}>×</button></header>
      <div className="sp-notification-list" aria-live="polite">
        {loading ? <p className="sp-notification-empty" role="status">{tr("Loading notifications…")}</p>
          : loadError ? <p className="sp-notification-empty" role="alert">{tr("Unable to load notifications.")} <button type="button" onClick={() => void load()}>{tr("Retry")}</button></p>
          : items.length === 0 ? <p className="sp-notification-empty">{tr("You are all caught up.")}</p>
          : items.map((notice) => <Link key={notice.id} to={notificationHref(notice.link, allTo)} className={`sp-notification-item${notice.readAt ? " is-read" : " is-unread"}`} onClick={() => { void markRead(notice); setOpen(false) }}>
              <span className="sp-notification-item__copy"><strong>{notificationCategoryLabel(notice.category)}</strong><span>{notificationMessage(notice.message)}</span><small>{date(notice.createdAt)}</small></span>
              {notice.readAt ? <Check size={16} /> : <span className="sp-notification-unread-dot" />}
            </Link>)}
      </div>
      <Link className="sp-notification-all" to={allTo} onClick={() => setOpen(false)}>{tr("View all notifications")} <ExternalLink size={14} /></Link>
    </section>}
  </div>
}
