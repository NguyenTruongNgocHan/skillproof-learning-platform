import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useEffect, useState } from "react"
import { Link } from "react-router-dom"
import {
  Users,
  Building2,
  BookOpen,
  Library,
  ShieldCheck,
  MessageSquare,
  GraduationCap,
  ClipboardList,
  ArrowUpRight,
  RefreshCcw,
  Activity,
  Swords,
  CreditCard,
  Award,
} from "lucide-react"
import AppShell from "@/layouts/AppShell"
import AdminPageHeader from "../components/AdminPageHeader"
import AdminStatusBadge from "../components/AdminStatusBadge"
import { adminOrganizationApi, type OrganizationReviewRow } from "../api/adminOrganizationApi"
import { analyticsApi } from "@/features/shared/analytics/api/analyticsApi"
import "../styles/admin-console.css"

type Metrics = Record<string, unknown>
const value = (source: Metrics | null, key: string) => {
  const n = Number(source?.[key])
  return Number.isFinite(n) ? n : null
}
const count = (n: number | null) => n == null ? "—" : n.toLocaleString()
const money = (n: number | null) => n == null ? "—" : `${n.toLocaleString()} ₫`

const sections = [
  { title: "Organization applications", path: "/admin/organizations", icon: Building2, description: "Verification queue" },
  { title: "Issuer applications", path: "/admin/issuers", icon: ShieldCheck, description: "Issuer authorizations" },
  { title: "Course review", path: "/admin/course-review", icon: BookOpen, description: "Course versions" },
  { title: "Resource review", path: "/admin/library", icon: Library, description: "Learning resources" },
  { title: "Organizations", path: "/admin/organization-status", icon: GraduationCap, description: "Governance" },
  { title: "Certificates", path: "/admin/certificates", icon: ShieldCheck, description: "Certificate actions" },
  { title: "Feedback", path: "/admin/feedback", icon: MessageSquare, description: "Report moderation" },
  { title: "Accounts", path: "/admin/accounts", icon: Users, description: "Identity & access" },
]

export default function AdminPage() {
  useUiLocale()
  const [overview, setOverview] = useState<Metrics | null>(null)
  const [activity, setActivity] = useState<Metrics | null>(null)
  const [priority, setPriority] = useState<OrganizationReviewRow[]>([])
  const [errors, setErrors] = useState<string[]>([])
  const [loading, setLoading] = useState(false)
  const [refresh, setRefresh] = useState(0)

  useEffect(() => {
    let active = true
    setLoading(true)
    Promise.allSettled([
      analyticsApi.adminOverview(),
      analyticsApi.adminActivity(),
      adminOrganizationApi.pending(),
    ]).then((results) => {
      if (!active) return
      const nextErrors: string[] = []
      if (results[0].status === "fulfilled") setOverview(results[0].value)
      else nextErrors.push(tr("Platform overview metrics could not be loaded."))
      if (results[1].status === "fulfilled") setActivity(results[1].value)
      else nextErrors.push(tr("Learning activity metrics could not be loaded."))
      if (results[2].status === "fulfilled") setPriority(results[2].value)
      else nextErrors.push(tr("Organization review queue could not be loaded."))
      setErrors(nextErrors)
      setLoading(false)
    })
    return () => { active = false }
  }, [refresh])

  const stats = [
    { name: "Active accounts", key: "active_accounts", detail: "Accounts with active status", href: "/admin/accounts" },
    { name: "Approved organizations", key: "approved_organizations", detail: "Approved organization profiles", href: "/admin/organization-status" },
    { name: "Published courses", key: "published_courses", detail: "Courses currently published", href: "/admin/course-review" },
    { name: "Enrollments", key: "enrollments", detail: "All course enrollments", href: "/admin/course-review" },
  ]
  const activityStats = [
    { label: "Learner sessions", key: "learner_sessions_30d", icon: Activity },
    { label: "Learning time", key: "learning_seconds_30d", icon: GraduationCap, suffix: " sec" },
    { label: "Discovery interactions", key: "discovery_interactions_30d", icon: Users },
    { label: "Assessment attempts", key: "assessment_attempts_30d", icon: ClipboardList },
    { label: "Lesson quiz attempts", key: "lesson_quiz_attempts_30d", icon: BookOpen },
  ]
  const outcomes = [
    { label: "Completed enrollments", key: "completed_enrollments", icon: GraduationCap },
    { label: "Paid orders", key: "paid_orders", icon: CreditCard },
    { label: "Gross paid", key: "gross_paid_minor", icon: CreditCard, currency: true },
    { label: "On-chain certificates", key: "onchain_certificates", icon: Award },
    { label: "Completed battles", key: "completed_battles", icon: Swords },
  ]

  return (
    <AppShell>
      <section className="adm-page">
        <AdminPageHeader
          eyebrow={tr("Platform administration")}
          title={tr("Overview")}
          description={tr("Live platform metrics and review work currently exposed by the backend.")}
          actions={<button className="adm-btn" onClick={() => setRefresh((x) => x + 1)} disabled={loading}><RefreshCcw size={15} /> {tr(loading ? "Loading…" : "Refresh")}</button>}
        />
        {errors.map((error) => <p className="adm-error" role="alert" key={error}>{error}</p>)}

        <div className="adm-stats">
          {stats.map((stat) => (
            <Link key={stat.key} to={stat.href} className="adm-stat" style={{ textDecoration: "none", color: "inherit" }}>
              <div className="adm-muted">{tr(stat.name)} <ArrowUpRight size={14} style={{ float: "right" }} /></div>
              <strong>{count(value(overview, stat.key))}</strong>
              <span className="adm-muted">{tr(stat.detail)}</span>
            </Link>
          ))}
        </div>

        <section className="adm-panel">
          <div className="adm-panel-head"><div><h2>{tr("Learning activity · Last 30 days")}</h2><span className="adm-muted">{tr("Aggregated activity returned by the admin analytics API")}</span></div></div>
          <div className="adm-stats">
            {activityStats.map(({ label, key, icon: Icon, suffix }) => {
              const metric = value(activity, key)
              return <article className="adm-stat" key={key}><div className="adm-muted"><Icon size={15} /> {tr(label)}</div><strong>{metric == null ? "—" : `${count(metric)}${suffix ?? ""}`}</strong></article>
            })}
          </div>
        </section>

        <section className="adm-panel">
          <div className="adm-panel-head"><div><h2>{tr("Platform outcomes")}</h2><span className="adm-muted">{tr("Current aggregate totals from the backend")}</span></div></div>
          <div className="adm-stats">
            {outcomes.map(({ label, key, icon: Icon, currency }) => {
              const metric = value(overview, key)
              return <article className="adm-stat" key={key}><div className="adm-muted"><Icon size={15} /> {tr(label)}</div><strong>{currency ? money(metric) : count(metric)}</strong></article>
            })}
          </div>
        </section>

        <section className="adm-panel adm-priority">
          <div className="adm-panel-head">
            <div><h2>{tr("Action required")}</h2><span className="adm-muted">{tr("Organization applications awaiting a decision")}</span></div>
            <Link to="/admin/organizations" className="adm-btn">{tr("Open queue")} <ArrowUpRight size={14} /></Link>
          </div>
          {priority.length ? <div className="adm-priority-list">
            {priority.slice(0, 5).map((o) => <Link key={o.id} to="/admin/organizations" className="adm-priority-row">
              <span className="adm-person"><span className="adm-avatar">{String(o.display_name ?? "?").slice(0, 2).toUpperCase()}</span><span><strong className="adm-primary-cell">{o.display_name}</strong><small className="adm-secondary-cell">{o.legal_name} · {String(o.country_code ?? "—")}</small></span></span>
              <AdminStatusBadge value={o.status} /><ArrowUpRight size={16} />
            </Link>)}
          </div> : <div className="adm-empty"><strong>{tr("Organization review queue is clear")}</strong><span>{tr("No pending applications returned by the current queue endpoint.")}</span></div>}
        </section>

        <section className="adm-panel">
          <div className="adm-panel-head"><div><h2>{tr("Review center & governance")}</h2><span className="adm-muted">{tr("Jump to the appropriate operational queue")}</span></div><ClipboardList size={19} /></div>
          <div className="adm-quicklinks">{sections.map((s) => <Link to={s.path} key={s.path}><s.icon size={18} /><span>{tr(s.title)}<span className="adm-secondary-cell">{tr(s.description)}</span></span><ArrowUpRight size={14} style={{ marginLeft: "auto" }} /></Link>)}</div>
        </section>
      </section>
    </AppShell>
  )
}
