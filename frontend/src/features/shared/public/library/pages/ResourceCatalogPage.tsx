import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback } from "react"
import { Link } from "react-router-dom"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import { apiClient } from "@/api/client/apiClient"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import "@/features/shared/organization/styles/organizer.css"
export default function ResourceCatalogPage() {
  useUiLocale()

  const remote = useRemote(
    useCallback(
      () => apiClient.get<Record<string, unknown>[]>(`/library/resources?limit=50`).then((rows) => rows.map((r) => ({ id: String(r.id ?? r.resource_id ?? ""), title: String(r.title ?? ""), summary: String(r.description ?? r.summary ?? ""), priceVnd: 0 }))),
      [],
    ),
  )
  return (
    <>
      <PublicHeader />
      <main className="sporg">
        <h1>{tr("Learning resources")}</h1>
        <p>
          {tr(
            "Read articles and access real files shared by verified publishers and community contributors.",
          )}
        </p>
        <RemoteState {...remote} retry={remote.reload} />
        <div className="sporg-grid">
          {remote.data?.map((r) => (
            <article key={r.id} className="sporg-card">
              <h2>{r.title}</h2>
              <p>{r.summary}</p>
              <p>{r.priceVnd === 0 ? tr("Free") : `${r.priceVnd.toLocaleString("vi-VN")} VND`}</p>
              <Link to={`/resources/${r.id}`}>{tr("View resource →")}</Link>
            </article>
          ))}
        </div>
        {remote.data?.length === 0 && <p>{tr("No public resources on this page.")}</p>}
      </main>
      <PublicFooter />
    </>
  )
}
