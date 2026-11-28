import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useState } from "react"
import { FileText, Plus } from "lucide-react"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { useAction, useRemote } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import { libraryApi } from "../../../shared/library/api/libraryApi"
import type { LibraryResource } from "../../../shared/library/types/library.types"
import { LibraryEditor } from "../../../shared/library/components/LibraryEditor"
export default function OrganizationLibraryPage() {
  useUiLocale()

  const [editorBusy, setEditorBusy] = useState(false)
  const { organization, grants } = useOrganizationContext()
  const org = organization?.id ?? ""
  const remote = useRemote(
    useCallback(
      () => (grants.includes("MANAGE_CONTENT") ? libraryApi.list(org) : Promise.resolve([])),
      [org, grants],
    ),
  )
  const action = useAction(remote.reload)
  const [search, setSearch] = useState(""),
    [create, setCreate] = useState(false),
    [selected, setSelected] = useState<LibraryResource | null>(null)
  return (
    <OrganizerSurface
      title={tr("Resource library")}
      description={tr("Share articles and files, with free, paid or restricted access.")}
      authority="MANAGE_CONTENT"
    >
      <div className="sporg-toolbar">
        <input
          aria-label={tr("Search resources")}
          placeholder={tr("Search resources…")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <Button
          onClick={() => {
            setSelected(null)
            setCreate(true)
          }}
        >
          <Plus size={16} /> {tr("Add resource")}
        </Button>
      </div>
      <RemoteState {...remote} retry={remote.reload} />
      <ActionNotice {...action} />
      {remote.data?.length === 0 && (
        <section className="sporg-empty">
          <FileText size={32} />
          <h2>{tr("Your resource library")}</h2>
          <p>{tr("Create an article or attach learning files, then submit for review.")}</p>
        </section>
      )}
      {remote.data
        ?.filter((r) => (r.title + " " + r.summary).toLowerCase().includes(search.toLowerCase()))
        .map((r) => (
          <section className="sporg-card sporg-assignment-row" key={r.id}>
            <div>
              <span className={`sporg-badge sporg-badge-${r.status.toLowerCase()}`}>
                {r.status.toLowerCase()}
              </span>
              <h3>{r.title}</h3>
              <p>{r.summary}</p>
              <small>
                {r.accessMode === "RESTRICTED"
                  ? tr("Restricted")
                  : r.priceVnd === 0
                    ? tr("Free")
                    : new Intl.NumberFormat("vi-VN", {
                        style: "currency",
                        currency: "VND",
                      }).format(r.priceVnd)}
              </small>
              {r.reviewReason && (
                <p>
                  {tr("Review:")}
                  {r.reviewReason}
                </p>
              )}
            </div>
            <div className="sporg-actions">
              <Button
                variant="outline"
                onClick={() => {
                  setCreate(false)
                  setSelected(r)
                }}
              >
                {tr("Open")}
              </Button>
              {r.status === "DRAFT" && (
                <Button
                  disabled={action.busy}
                  onClick={() => {
                    if (window.confirm(tr("Submit this resource for administrator review?")))
                      void action.run(
                        () => libraryApi.submit(r.id),
                        tr("Resource submitted for review."),
                      )
                  }}
                >
                  {tr("Submit for review")}
                </Button>
              )}
            </div>
          </section>
        ))}
      {(create || selected) && (
        <WorkspaceDialog
          busy={editorBusy}
          title={selected?.title ?? tr("Create library resource")}
          close={() => {
            if (window.confirm(tr("Close this resource editor?"))) {
              setCreate(false)
              setSelected(null)
            }
          }}
        >
          <LibraryEditor
            onBusyChange={setEditorBusy}
            org={org}
            value={selected}
            created={(r) => {
              setCreate(false)
              setSelected(r)
              remote.reload()
            }}
            refresh={remote.reload}
          />
        </WorkspaceDialog>
      )}
    </OrganizerSurface>
  )
}
