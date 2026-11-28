import { useCallback, useMemo, useState } from "react"
import { motivationApi } from "@/features/learner/talent/api/motivationApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { Empty, Field, WorkspacePage } from "@/components/workspace/WorkspacePage"
import { useT } from "@/locales/index"
import Button from "@/components/ui/Button"

function monthKey(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`
}

export default function LeaderboardPage() {
  const t = useT()
  const months = useMemo(
    () =>
      Array.from({ length: 12 }, (_, offset) => {
        const date = new Date()
        date.setDate(1)
        date.setMonth(date.getMonth() - offset)
        return monthKey(date)
      }),
    [],
  )
  const [period, setPeriod] = useState(months[0])
  const remote = useRemote(useCallback(() => motivationApi.leaderboard(period), [period]))
  const rows = remote.data ?? []

  return (
    <WorkspacePage title={t("Leaderboard")}>
      <p>
        {t(
          "Monthly points come from completed courses, approved question contributions and battle activity.",
        )}
      </p>
      <section className="sporg-card sporg-toolbar">
        <Field label={t("Leaderboard period")}>
          <select value={period} onChange={(event) => setPeriod(event.target.value)}>
            {months.map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </select>
        </Field>
        <Button variant="outline" onClick={remote.reload} disabled={remote.loading}>
          {t("Refresh")}
        </Button>
      </section>
      <RemoteState {...remote} retry={remote.reload} />
      {!remote.loading && rows.length === 0 && (
        <Empty title={t("No leaderboard entries for this period")} />
      )}
      {rows.length > 0 && (
        <div className="freeze-table-wrap">
          <table className="freeze-table">
            <thead>
              <tr>
                <th>{t("Rank")}</th>
                <th>{t("Learner")}</th>
                <th>{t("Points")}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row, index) => (
                <tr key={row.id}>
                  <td>{index + 1}</td>
                  <td>{row.display_name}</td>
                  <td>{row.points.toLocaleString()}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <section className="sporg-card">
        <h2>{t("How motivation points work")}</h2>
        <p>
          {t(
            "The backend exposes the selected period leaderboard. A personal event-by-event points history is not available through the current API.",
          )}
        </p>
      </section>
    </WorkspacePage>
  )
}
