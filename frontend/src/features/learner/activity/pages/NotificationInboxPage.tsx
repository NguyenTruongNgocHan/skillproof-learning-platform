import { useCallback, useState } from "react"
import { operationsApi } from "@/features/shared/operations/api/operationsApi"
import type { Notice, Page } from "@/features/shared/operations/types/operations.types"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Empty } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"
import { Link } from "react-router-dom"
import { date, useT } from "@/locales/index"
import {
  notificationCategoryLabel,
  notificationHref,
  notificationMessage,
} from "@/features/shared/operations/utils/notificationPresentation"

export default function NotificationInboxPage() {
  const t = useT()
  const [pageNumber, setPageNumber] = useState(0)
  const remote = useRemote(
    useCallback(() => operationsApi.notices(pageNumber), [pageNumber]),
  )
  const action = useAction(remote.reload)
  const page = remote.data as Page<Notice> | null

  return (
    <WorkspacePage title={t("Notifications")}>
      <RemoteState {...remote} retry={remote.reload} />
      <ActionNotice {...action} />
      {!remote.loading && page?.content.length === 0 ? <Empty title={t("No notifications yet.")} /> : null}
      {!!page?.content.length && <section className="sporg-card" aria-label={t("Notifications")}>
        {page?.content.map((notice) => (
          <article className="sporg-evidence-row" key={notice.id}>
            <div>
              <strong>{notificationCategoryLabel(notice.category)}</strong>
              <p>{notificationMessage(notice.message)}</p>
              <small>{date(notice.createdAt)}</small>
            </div>
            <Link to={notificationHref(notice.link, "/app")}>
              {t("Open")}
            </Link>
            {!notice.readAt && (
              <Button
                variant="outline"
                disabled={action.busy}
                onClick={() => void action.run(() => operationsApi.read(notice.id), t("Marked as read."))}
              >
                {t("Mark read")}
              </Button>
            )}
          </article>
        ))}
      </section>}
      {!!page?.content.length && <div className="sporg-actions">
        <Button variant="outline" disabled={pageNumber === 0} onClick={() => setPageNumber((n) => n - 1)}>
          {t("Previous")}
        </Button>
        <span>{t("Page {number}", { number: pageNumber + 1 })}</span>
        <Button variant="outline" disabled={!page || pageNumber + 1 >= page.totalPages} onClick={() => setPageNumber((n) => n + 1)}>
          {t("Next")}
        </Button>
      </div>}
    </WorkspacePage>
  )
}
