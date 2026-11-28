import { Link } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import AppShell from "@/layouts/AppShell"
import AdminPageHeader from "../components/AdminPageHeader"
import "../styles/admin-console.css"

export default function AdminCourseModerationPage() {
  useUiLocale()
  return <AppShell><section className="adm-page">
    <AdminPageHeader eyebrow={tr("Content governance")} title={tr("Course moderation")} description={tr("The current backend supports review and publication decisions for submitted course versions.")} />
    <p className="adm-error" role="status">{tr("Course suspension and restoration are not implemented in the current backend. Required APIs: GET /api/v1/admin/courses and POST /api/v1/admin/courses/{courseId}/moderation.")}</p>
    <section className="adm-panel adm-governance-detail"><h2>{tr("Available course review flow")}</h2><p>{tr("Administrators can inspect submitted versions and approve or reject them with a reason.")}</p><Link className="adm-btn adm-btn-primary" to="/admin/course-review">{tr("Open course review queue")}</Link></section>
  </section></AppShell>
}
