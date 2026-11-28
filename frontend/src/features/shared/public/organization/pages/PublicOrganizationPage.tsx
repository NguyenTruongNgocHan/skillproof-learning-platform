import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback } from "react"
import { Link, useParams } from "react-router-dom"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import { catalogApi } from "@/features/shared/course/api/catalogApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { useMarketingEvent } from "@/features/shared/analytics/hooks/useMarketingEvent"
import Button from "@/components/ui/Button"
import "../../../organization/styles/organizer.css"

export default function PublicOrganizationPage() {
  useUiLocale()
  const { id = "" } = useParams()
  const page = useRemote(useCallback(() => catalogApi.list(0), []))
  const courses = (page.data ?? []).filter((course) => course.organizationId === id)
  useMarketingEvent(id || undefined, undefined, "ORG_VIEW")
  return (
    <>
      <PublicHeader />
      <main className="sporg">
        <Link to="/catalog">{tr("← Explore courses")}</Link>
        <section className="sporg-card">
          <h1>{tr("Organization")}</h1>
          <p>{tr("Organization ID")}: <code>{id}</code></p>
          <p role="note">{tr("The backend does not currently expose a public organization profile, branding, or organization-specific course listing endpoint. Courses below are filtered from the public course catalog response.")}</p>
        </section>
        <h2>{tr("Public courses")}</h2>
        <RemoteState {...page} retry={page.reload} />
        <div className="sporg-grid">
          {courses.map((course) => <article key={course.id} className="sporg-card"><h3>{course.title}</h3><p>{course.summary}</p><Link to={`/catalog/${course.id}`}>{tr("View course →")}</Link></article>)}
        </div>
        {page.data && courses.length === 0 && <p>{tr("No organization courses were found on the first public catalog page. The backend needs server-side organization filtering for complete pagination.")}</p>}
        <div className="sporg-actions"><Button asChild variant="outline"><Link to="/catalog">{tr("Browse all courses")}</Link></Button></div>
      </main>
      <PublicFooter />
    </>
  )
}
