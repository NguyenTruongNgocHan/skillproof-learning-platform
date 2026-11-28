import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useEffect, useState } from "react"
import { apiClient } from "@/api/client/apiClient"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import Input from "@/components/ui/Input"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { WorkspacePage, Field, Status, Empty } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"
import { useBattle } from "../hooks/useBattle"
import { useT, date } from "@/locales/index"
import "../styles/battle-page.css"
interface History {
  rating_event_id: string
  battle_id: string
  calculated_at: string
  rating_before: number
  rating_after: number
  rating_delta: number
}
export default function BattlePage() {
  useUiLocale()
  const t = useT()
  const { user } = useAuth()
  const { setDirty } = useOrganizationContext()
  const game = useBattle()
  const history = useRemote(
    useCallback(() => apiClient.get<History[]>("/me/battle-rating/history?limit=50&offset=0"), []),
  )
  const reloadHistory = history.reload
  const [skill, setSkill] = useState("")
  const [remaining, setRemaining] = useState(0)
  const [matchingSeconds, setMatchingSeconds] = useState(0)
  const [option, setOption] = useState("")
  const snapshot = game.snapshot
  const snapshotStatus = snapshot?.battle.status
  const activeBattle = Boolean(snapshotStatus && snapshotStatus !== "FINISHED")
  const position = snapshot?.question?.position ?? 0
  useEffect(() => {
    setOption("")
  }, [snapshot?.battle.id, position])
  useEffect(() => {
    const tick = () =>
      setRemaining(
        snapshot?.question
          ? Math.max(
              0,
              Math.ceil((Date.parse(snapshot.question.closesAt) - Date.now() - game.offset) / 1000),
            )
          : 0,
      )
    tick()
    const timer = setInterval(tick, 250)
    return () => clearInterval(timer)
  }, [snapshot?.question, game.offset])
  useEffect(() => {
    if (!game.queued) {
      setMatchingSeconds(0)
      return
    }
    const startedAt = Date.now()
    const tick = () => setMatchingSeconds(Math.floor((Date.now() - startedAt) / 1000))
    tick()
    const timer = window.setInterval(tick, 1000)
    return () => window.clearInterval(timer)
  }, [game.queued])
  useEffect(() => {
    setDirty("battle", activeBattle)
    return () => setDirty("battle", false)
  }, [activeBattle, setDirty])
  useEffect(() => {
    if (snapshotStatus === "FINISHED") reloadHistory()
  }, [snapshotStatus, reloadHistory])
  const busy = game.connection !== "CONNECTED"
  const finished = snapshot?.battle.status === "FINISHED"
  return (
    <WorkspacePage title={t("Battle arena")} actions={<Status value={game.connection} />}>
      {game.error && (
        <p role="alert" className="sporg-alert">
          {t(game.error)}
        </p>
      )}
      <section className="sporg-card">
        <div className="sporg-toolbar">
          <Field label={t("Skill ID")}>
            <Input
              disabled={game.queued || Boolean(snapshot && !finished)}
              value={skill}
              onChange={(e) => setSkill(e.target.value.trim())}
              placeholder={t("Enter a skill UUID")}
            />
          </Field>
          {busy ? (
            <Button onClick={() => void game.connect()} disabled={game.connection === "CONNECTING"}>
              {t("Connect")}
            </Button>
          ) : game.queued ? (
            <Button variant="outline" onClick={game.leave}>
              {t("Cancel matchmaking")}
            </Button>
          ) : (
            (!snapshot || finished) && (
              <Button disabled={!skill} onClick={() => game.join(skill)}>
                {t("Find opponent")}
              </Button>
            )
          )}
        </div>
        {game.queued && (
          <div className="battle-match-backdrop" role="presentation">
            <section
              className="battle-match-dialog"
              role="dialog"
              aria-modal="true"
              aria-labelledby="battle-match-title"
            >
              <span className="battle-match-spinner" aria-hidden="true" />
              <p className="battle-match-eyebrow">{t("REALTIME MATCHMAKING")}</p>
              <h2 id="battle-match-title">{t("Finding an opponent")}</h2>
              <p>
                {t(
                  "We are matching you with a learner in the same skill area. You can cancel at any time.",
                )}
              </p>
              <div className="battle-match-metadata">
                <span>{t("Skill")}</span>
                <strong>{skill || t("Selected skill")}</strong>
                <span>{t("Waiting time")}</span>
                <strong>
                  {`${String(Math.floor(matchingSeconds / 60)).padStart(2, "0")}:${String(
                    matchingSeconds % 60,
                  ).padStart(2, "0")}`}
                </strong>
              </div>
              <Button variant="outline" onClick={game.leave}>
                {t("Cancel matchmaking")}
              </Button>
            </section>
          </div>
        )}
        <div aria-live="polite">
          {snapshot && (
            <>
              <div className="freeze-score">
                {snapshot.participants.map((p) => (
                  <div className="freeze-stat" key={p.learner_id}>
                    <small>{t(p.learner_id === user?.id ? tr("You") : tr("Opponent"))}</small>
                    <strong>{p.score}</strong>
                    <Status
                      value={
                        p.outcome ??
                        (snapshot.battle.status === "READY"
                          ? p.ready
                            ? "READY"
                            : "WAITING"
                          : snapshot.battle.status)
                      }
                    />
                  </div>
                ))}
                <span className="freeze-timer">
                  {remaining}
                  {tr("s")}
                </span>
              </div>
              {snapshot.battle.status === "READY" && (
                <div className="sporg-toolbar">
                  <p>{t("Both learners must confirm readiness before the questions begin.")}</p>
                  {snapshot.participants.find((participant) => participant.learner_id === user?.id)
                    ?.ready ? (
                    <Status value="READY" />
                  ) : (
                    <Button disabled={busy} onClick={game.ready}>
                      {t("I’m ready")}
                    </Button>
                  )}
                </div>
              )}
              {snapshot.battle.status === "IN_PROGRESS" && !snapshot.question && (
                <Button disabled={busy} onClick={game.finish}>
                  {t("Finish battle")}
                </Button>
              )}
              {snapshot.question && (
                <>
                  <p>
                    {t("Question {number} of {count}", {
                      number: position,
                      count: snapshot.battle.question_count,
                    })}
                  </p>
                  <h2 className="freeze-question-stem">{snapshot.question.stem}</h2>
                  <div className="freeze-options">
                    {snapshot.question.options.map((o) => (
                      <label className="freeze-option" key={o.id}>
                        <input
                          type="radio"
                          name="battle-answer"
                          disabled={
                            busy ||
                            remaining === 0 ||
                            Boolean(game.submitted[position]) ||
                            Boolean(game.pending && game.pending.position === position)
                          }
                          checked={
                            (game.submitted[position] ?? game.pending?.optionId ?? option) === o.id
                          }
                          onChange={() => setOption(o.id)}
                        />
                        {o.body}
                      </label>
                    ))}
                  </div>
                  <Button
                    disabled={
                      busy ||
                      remaining === 0 ||
                      Boolean(game.submitted[position]) ||
                      (!option && !game.pending)
                    }
                    onClick={() => game.answer(position, option)}
                  >
                    {t(
                      game.submitted[position]
                        ? tr("Answer received")
                        : game.pending
                          ? tr("Retry answer")
                          : tr("Submit answer"),
                    )}
                  </Button>
                </>
              )}
              {finished && (
                <>
                  <Status value={snapshot.result?.effective_status ?? snapshot.result?.status} />
                  <h2>
                    {t(
                      snapshot.result?.effective_status === "EXPIRED" ||
                        snapshot.result?.effective_status === "CANCELLED"
                        ? tr("Battle ended without a result")
                        : !snapshot.result?.winner_id
                          ? tr("Draw")
                          : snapshot.result.winner_id === user?.id
                            ? tr("You won")
                            : tr("Battle complete"),
                    )}
                  </h2>
                </>
              )}
            </>
          )}
        </div>
      </section>
      <section className="sporg-card">
        <h2>{t("Battle history")}</h2>
        <RemoteState {...history} retry={history.reload} />
        {!history.loading && history.data?.length === 0 ? (
          <Empty title={t("No battle matches yet.")} />
        ) : history.data?.length ? (
          <div className="freeze-table-wrap">
            <table className="freeze-table">
              <thead>
                <tr>
                  <th>{t("Date")}</th>
                  <th>{t("Rating before")}</th>
                  <th>{t("Rating change")}</th>
                </tr>
              </thead>
              <tbody>
                {history.data.map((h) => (
                  <tr key={h.rating_event_id}>
                    <td>{date(h.calculated_at)}</td>
                    <td>{h.rating_before}</td>
                    <td>
                      {h.rating_delta > 0 ? "+" : ""}
                      {h.rating_delta}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </section>
    </WorkspacePage>
  )
}
