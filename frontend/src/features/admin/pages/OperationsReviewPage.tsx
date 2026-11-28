import { useCallback, useState } from "react"
import { t as tr, useLocale as useUiLocale, useT, date } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Field, Status, Ref, Empty } from "@/components/workspace/WorkspacePage"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import Button from "@/components/ui/Button"

type Row = Record<string, unknown> & { id?: string; status?: string; created_at?: string }
type Kind = "battles" | "community" | "proofs"
const idOf = (row: Row) => String(row.id ?? row.report_id ?? row.operation_id ?? "")
const parseParticipants = (raw: unknown): Row[] => {
  if (Array.isArray(raw)) return raw as Row[]
  if (typeof raw !== "string") return []
  try {
    const parsed: unknown = JSON.parse(raw)
    return Array.isArray(parsed) ? (parsed as Row[]) : []
  } catch {
    return []
  }
}

export default function OperationsReviewPage({ kind }: { kind: Kind }) {
  useUiLocale()
  const t = useT()
  const endpoint =
    kind === "community"
      ? "/admin/community/reports"
      : kind === "battles"
        ? "/admin/battles?limit=100&offset=0"
        : "/admin/certificate-chain-operations"
  const remote = useRemote(useCallback(() => apiClient.get<Row[]>(endpoint), [endpoint]))
  const [selected, setSelected] = useState<Row | null>(null)
  const [reason, setReason] = useState("")
  const action = useAction(remote.reload)
  const title =
    kind === "battles"
      ? tr("Battle audit")
      : kind === "community"
        ? tr("Community reports")
        : tr("Blockchain operations")

  async function moderate(status: "RESOLVED" | "DISMISSED") {
    if (!selected || !reason.trim()) return
    await action.run(async () => {
      await apiClient.post(
        `/admin/community/reports/${encodeURIComponent(idOf(selected))}/moderate`,
        { status, resolution: reason.trim() },
      )
      setSelected(null)
      setReason("")
    }, t("Decision saved"))
  }

  return (
    <WorkspacePage title={t(title)}>
      {kind === "battles" ? (
        <>
          <p className="adm-muted">
            {t(
              "Read-only match trace: participants, skill, lifecycle timestamps, scores, outcomes and rating changes.",
            )}
          </p>
          <RemoteState {...remote} retry={remote.reload} />
          <ActionNotice {...action} />
          <div className="freeze-table-wrap">
            <table className="freeze-table">
              <thead>
                <tr>
                  <th>{t("Battle")}</th>
                  <th>{t("Mode")}</th>
                  <th>{t("Skill")}</th>
                  <th>{t("Status")}</th>
                  <th>{t("Players")}</th>
                  <th>{t("Created")}</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {remote.data?.map((row) => {
                  const id = idOf(row)
                  const players = parseParticipants(row.participants_json)
                  return (
                    <tr key={id}>
                      <td>
                        <Ref value={id} />
                      </td>
                      <td>{String(row.mode ?? "—")}</td>
                      <td>{String(row.skill_name ?? row.skill_id ?? "—")}</td>
                      <td>
                        <Status value={String(row.status ?? "UNKNOWN")} />
                      </td>
                      <td>{Number(row.participant_count ?? players.length)}</td>
                      <td>{date(String(row.created_at ?? ""))}</td>
                      <td>
                        <Button variant="outline" onClick={() => setSelected(row)}>
                          {t("Inspect")}
                        </Button>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          {remote.data?.length === 0 && <Empty title={t("No battles recorded yet")} />}
          {selected && (
            <WorkspaceDialog title={t("Battle trace")} busy={false} close={() => setSelected(null)}>
              <dl className="adm-detail-grid">
                <dt>{t("Battle ID")}</dt>
                <dd>
                  <Ref value={idOf(selected)} />
                </dd>
                <dt>{t("Mode / status")}</dt>
                <dd>
                  {String(selected.mode ?? "—")} / {String(selected.status ?? "—")}
                </dd>
                <dt>{t("Skill")}</dt>
                <dd>{String(selected.skill_name ?? selected.skill_id ?? "—")}</dd>
                <dt>{t("Started / ended")}</dt>
                <dd>
                  {date(String(selected.started_at ?? ""))} /{" "}
                  {selected.ended_at ? date(String(selected.ended_at)) : "—"}
                </dd>
                <dt>{t("Ready deadline")}</dt>
                <dd>
                  {selected.ready_deadline_at ? date(String(selected.ready_deadline_at)) : "—"}
                </dd>
              </dl>
              <h3>{t("Participants and rating events")}</h3>
              <div className="freeze-table-wrap">
                <table className="freeze-table">
                  <thead>
                    <tr>
                      <th>{t("Learner")}</th>
                      <th>{t("Outcome")}</th>
                      <th>{t("Score")}</th>
                      <th>{t("Rating")}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {parseParticipants(selected.participants_json).map((player) => (
                      <tr key={String(player.userId)}>
                        <td>{String(player.displayName ?? player.userId ?? "—")}</td>
                        <td>{String(player.outcome ?? "—")}</td>
                        <td>{String(player.finalScore ?? "—")}</td>
                        <td>
                          {player.ratingBefore == null
                            ? "—"
                            : `${player.ratingBefore} → ${player.ratingAfter} (${Number(player.ratingDelta) > 0 ? "+" : ""}${String(player.ratingDelta)})`}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </WorkspaceDialog>
          )}
        </>
      ) : (
        <>
          <RemoteState {...remote} retry={remote.reload} />
          <ActionNotice {...action} />
          <div className="freeze-table-wrap">
            <table className="freeze-table">
              <thead>
                <tr>
                  <th>{t("Reference")}</th>
                  <th>{t("Status")}</th>
                  <th>{t("Created")}</th>
                  <th>{t("Reason")}</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {remote.data?.map((row) => {
                  const id = idOf(row)
                  const status = String(row.status ?? "UNKNOWN")
                  const reasonText = String(
                    row.reason_code ?? row.last_error ?? row.operation_type ?? "—",
                  )
                  return (
                    <tr key={id}>
                      <td>
                        <Ref value={id} />
                      </td>
                      <td>
                        <Status value={status} />
                      </td>
                      <td>{date(String(row.created_at ?? ""))}</td>
                      <td>{reasonText}</td>
                      <td>
                        {kind === "proofs" ? (
                          <Button
                            variant="outline"
                            disabled={action.busy || status !== "SUBMITTED"}
                            onClick={() =>
                              void action.run(
                                () =>
                                  apiClient.post(
                                    `/admin/certificate-chain-operations/${encodeURIComponent(id)}/retry-reverted`,
                                  ),
                                t("Retry queued after chain revert"),
                              )
                            }
                          >
                            {t("Retry reverted")}
                          </Button>
                        ) : (
                          <Button
                            variant="outline"
                            onClick={() => {
                              setSelected(row)
                              setReason("")
                            }}
                          >
                            {t("Review")}
                          </Button>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          {remote.data?.length === 0 && <Empty title={t("No pending records")} />}
        </>
      )}
      {kind === "community" && selected && (
        <WorkspaceDialog
          title={t("Moderate community report")}
          busy={action.busy}
          close={() => setSelected(null)}
        >
          <p>
            {t("Report reason")}: {String(selected.reason_code ?? "—")}
          </p>
          <p>
            {t("Content ID")}: {String(selected.content_id ?? "—")}
          </p>
          <form className="sporg-form" onSubmit={(e) => e.preventDefault()}>
            <Field label={t("Resolution note")}>
              <textarea
                required
                maxLength={10000}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
              />
            </Field>
            <div className="sporg-actions">
              <Button
                variant="outline"
                disabled={!reason.trim() || action.busy}
                onClick={() => void moderate("DISMISSED")}
              >
                {t("Dismiss report")}
              </Button>
              <Button
                variant="destructive"
                disabled={!reason.trim() || action.busy}
                onClick={() => void moderate("RESOLVED")}
              >
                {t("Resolve report")}
              </Button>
            </div>
          </form>
          <ActionNotice {...action} />
        </WorkspaceDialog>
      )}
    </WorkspacePage>
  )
}
