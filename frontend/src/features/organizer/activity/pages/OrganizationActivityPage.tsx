import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { exportPagedCsv } from "@/utils/exportPagedCsv"
import { useCallback, useState } from "react"
import { Link } from "react-router-dom"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { operationsApi } from "../../../shared/operations/api/operationsApi"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { exportCsv } from "@/utils/exportCsv"
import Button from "@/components/ui/Button"
import {
  notificationCategoryLabel,
  notificationHref,
  notificationMessage,
} from "@/features/shared/operations/utils/notificationPresentation"
export default function OrganizationActivityPage() {
  useUiLocale()

  const { organization, grants } = useOrganizationContext()
  const org = organization?.id ?? ""
  const [page, setPage] = useState(0)
  const notices = useRemote(useCallback(() => operationsApi.notices(page), [page]))
  const audit = useRemote(
    useCallback(
      () =>
        grants.includes("MANAGE_MEMBERS") ? operationsApi.audit(org, page) : Promise.resolve(null),
      [org, page, grants],
    ),
  )
  const action = useAction(notices.reload)
  return (
    <OrganizerSurface
      title={tr("Activity & notifications")}
      description={tr("Review work requiring attention and the history of sensitive changes.")}
    >
      <RemoteState {...notices} retry={notices.reload} />
      <ActionNotice {...action} />
      <section className="sporg-card">
        <h2>{tr("Notifications")}</h2>
        {notices.data?.content.length === 0 && <p>{tr("No notifications yet.")}</p>}
        {notices.data?.content.map((n) => (
          <div key={n.id} className="sporg-evidence-row">
            <div>
              <strong>{notificationCategoryLabel(n.category)}</strong>
              <p>{notificationMessage(n.message)}</p>
              <small>{new Date(n.createdAt).toLocaleString()}</small>
            </div>
            <Link to={notificationHref(n.link, "/organizer")}>
              {tr("Open")}
            </Link>
            {!n.readAt && (
              <Button
                variant="outline"
                disabled={action.busy}
                onClick={() =>
                  void action.run(() => operationsApi.read(n.id), tr("Marked as read."))
                }
              >
                {tr("Mark read")}
              </Button>
            )}
          </div>
        ))}
      </section>
      {grants.includes("MANAGE_MEMBERS") && (
        <section className="sporg-card">
          <h2>{tr("Audit log")}</h2>
          <Button
            variant="outline"
            disabled={action.busy}
            onClick={() =>
              void action.run(
                () =>
                  exportPagedCsv(
                    "audit-all.csv",
                    (p) => operationsApi.audit(org, p),
                    (r) => ({ ...r }),
                  ),
                tr("Audit exported."),
              )
            }
          >
            {tr("Export all audit entries")}
          </Button>
          <Button
            variant="outline"
            disabled={!audit.data?.content.length}
            onClick={() =>
              exportCsv(
                "audit-page.csv",
                audit.data!.content.map((r) => ({ ...r })),
              )
            }
          >
            {tr("Export current page")}
          </Button>
          <RemoteState {...audit} retry={audit.reload} />
          {audit.data?.content.map((a) => (
            <div className="sporg-evidence-row" key={a.id}>
              <strong>{a.action}</strong>
              <p>{a.details}</p>
              <small>
                {a.actorId} · {new Date(a.createdAt).toLocaleString()}
              </small>
            </div>
          ))}
        </section>
      )}
      <div className="sporg-actions">
        <Button disabled={page === 0} onClick={() => setPage(page - 1)}>
          {tr("Previous")}
        </Button>
        <Button
          disabled={
            page + 1 >= Math.max(notices.data?.totalPages ?? 0, audit.data?.totalPages ?? 0)
          }
          onClick={() => setPage(page + 1)}
        >
          {tr("Next")}
        </Button>
      </div>
    </OrganizerSurface>
  )
}
