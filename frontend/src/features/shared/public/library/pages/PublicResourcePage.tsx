import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useState } from "react"
import { Link, useParams } from "react-router-dom"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import { apiClient } from "@/api/client/apiClient"
import { libraryApi } from "@/features/shared/library/api/libraryApi"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import type { LibraryResource } from "../../../library/types/library.types"
import "@/features/shared/organization/styles/organizer.css"
export default function PublicResourcePage() {
  useUiLocale()

  const { id = "" } = useParams()
  const { user } = useAuth()
  const [content, setContent] = useState<LibraryResource | null>(null)
  const remote = useRemote(
    useCallback(
      () =>
        libraryApi.list("").then((rows) => {
          const row = rows.find((item) => item.id === id)
          if (!row) throw new Error(tr("This resource is not in the current public resource result. A resource detail endpoint is needed for direct lookup."))
          return { id: row.id, title: row.title, summary: row.summary, priceVnd: row.priceVnd }
        }),
      [id],
    ),
  )
  const action = useAction()
  return (
    <>
      <PublicHeader />
      <main className="sporg">
        <Link to="/resources">{tr("← Resources")}</Link>
        <RemoteState {...remote} retry={remote.reload} />
        <ActionNotice {...action} />
        {remote.data && (
          <>
            <header className="sporg-heading">
              <h1>{remote.data.title}</h1>
              <p>{remote.data.summary}</p>
            </header>
            {user ? (
              <div className="sporg-actions">
                <Button
                  disabled={action.busy}
                  onClick={() =>
                    void action.run(
                        async () => {
                          const [resource, media] = await Promise.all([
                            libraryApi.list("").then((rows) => rows.find((item) => item.id === id)),
                            apiClient.get<Record<string, unknown>[]>(`/library/resources/${encodeURIComponent(id)}/media`),
                          ])
                          if (!resource) throw new Error(tr("Resource detail is unavailable."))
                          setContent({ ...resource, body: [resource.body, ...media.map((item) => String(item.original_filename ?? ""))].filter(Boolean).join("\n") })
                        },
                      tr("Resource opened."),
                    )
                  }
                >
                  {tr("Open with existing access")}
                </Button>
              </div>
            ) : (
              <Button asChild>
                <Link to="/login">{tr("Sign in to open")}</Link>
              </Button>
            )}
            {content && (
              <section className="sporg-card">
                <p className="sporg-lesson-body">{content.body}</p>
                <p>{tr("Resource media is listed by the backend. Asset preview requires the media asset listing/download UI.")}</p>
              </section>
            )}
          </>
        )}
      </main>
      <PublicFooter />
    </>
  )
}
