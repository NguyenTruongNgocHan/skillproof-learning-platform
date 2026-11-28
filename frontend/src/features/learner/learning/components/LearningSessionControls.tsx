import { useCallback, useEffect, useRef, useState } from "react"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import { useT } from "@/locales/index"
import { learningActivityApi, type LearningSession } from "../api/learningActivityApi"

const storageKey = (enrollmentId: string) => `skillproof.learning-session.${enrollmentId}`

export default function LearningSessionControls({
  enrollmentId,
  lessonId,
}: {
  enrollmentId: string
  lessonId: string
}) {
  const t = useT()
  const [session, setSession] = useState<LearningSession | null>(null)
  const sessionRef = useRef<LearningSession | null>(null)
  const action = useAction()
  const setCurrent = useCallback(
    (value: LearningSession | null) => {
      sessionRef.current = value
      setSession(value)
    if (value && ["ACTIVE", "PAUSED"].includes(value.status))
        sessionStorage.setItem(
          storageKey(enrollmentId),
          JSON.stringify({ id: value.id, targetType: value.targetType, targetId: value.targetId }),
        )
      else sessionStorage.removeItem(storageKey(enrollmentId))
    },
    [enrollmentId],
  )

  useEffect(() => {
    const saved = sessionStorage.getItem(storageKey(enrollmentId))
    if (!saved) return
    let previous: { id: string; targetType: string; targetId: string }
    try {
      previous = JSON.parse(saved) as typeof previous
    } catch {
      sessionStorage.removeItem(storageKey(enrollmentId))
      return
    }
    if (previous.targetType !== "LESSON" || previous.targetId !== lessonId) return
    let active = true
    void learningActivityApi.history()
      .then((rows) => {
        const existing = rows.find((row) => row.id === previous.id)
        if (!existing) throw new Error("Learning session is no longer available.")
        return existing.status === "PAUSED"
          ? learningActivityApi.transition(existing, "RESUME")
          : learningActivityApi.heartbeat(existing)
      })
      .then(
        (next) => {
          if (active) setCurrent(next)
        },
        () => {
          if (active) sessionStorage.removeItem(storageKey(enrollmentId))
        },
      )
    return () => {
      active = false
    }
  }, [enrollmentId, lessonId, setCurrent])

  useEffect(() => {
    if (!session || session.status !== "ACTIVE") return
    const heartbeat = window.setInterval(() => {
      if (document.visibilityState !== "visible") return
      void learningActivityApi
        .heartbeat(session)
        .then(setCurrent)
        .catch(() => {})
    }, 30_000)
    const onVisibility = () => {
      const current = sessionRef.current
      if (!current || current.status !== "ACTIVE") return
      if (document.visibilityState === "hidden") {
        void learningActivityApi
          .transition(current, "PAUSE")
          .then(setCurrent)
          .catch(() => {})
      }
    }
    document.addEventListener("visibilitychange", onVisibility)
    return () => {
      window.clearInterval(heartbeat)
      document.removeEventListener("visibilitychange", onVisibility)
    }
  }, [session, setCurrent])

  const start = useCallback(
    () =>
      action.run(async () => {
        const current = sessionStorage.getItem(storageKey(enrollmentId))
        if (current) {
          const saved = JSON.parse(current) as { targetId?: string }
          if (saved.targetId !== lessonId)
            throw new Error(
              "A learning session is already active for another lesson. Resume or end it first.",
            )
        }
        setCurrent(await learningActivityApi.start(enrollmentId, "LESSON", lessonId))
      }, t("Learning session started.")),
    [action, enrollmentId, lessonId, setCurrent, t],
  )
  const transition = (name: "pause" | "resume" | "complete") => {
    if (!session) return
    void action.run(
      async () => {
        const actionName = name === "pause" ? "PAUSE" : name === "resume" ? "RESUME" : "COMPLETE"
        const next = await learningActivityApi.transition(session, actionName)
        setCurrent(next)
      },
      t(name === "complete" ? "Learning time saved." : "Learning session updated."),
    )
  }

  return (
    <div className="sporg-card learning-session-controls" aria-live="polite">
      <div className="sporg-row">
        <div>
          <strong>{t("Study time for this lesson")}</strong>
          <small>
            {session
              ? `${t(session.status)} · ${Math.floor(session.activeSeconds / 60)} ${t("min")}`
              : t("Start a session to record active study time.")}
          </small>
        </div>
        {!session || ["COMPLETED", "EXITED", "TIMED_OUT"].includes(session.status) ? (
          <Button disabled={action.busy} onClick={() => void start()}>
            {t("Start tracking")}
          </Button>
        ) : (
          <div className="sporg-actions">
            {session.status === "ACTIVE" ? (
              <Button variant="outline" disabled={action.busy} onClick={() => transition("pause")}>
                {t("Pause")}
              </Button>
            ) : (
              <Button variant="outline" disabled={action.busy} onClick={() => transition("resume")}>
                {t("Resume")}
              </Button>
            )}
            <Button disabled={action.busy} onClick={() => transition("complete")}>
              {t("Finish session")}
            </Button>
          </div>
        )}
      </div>
      <ActionNotice {...action} />
      <small>{t("Active time is calculated by the server from session events.")}</small>
    </div>
  )
}
