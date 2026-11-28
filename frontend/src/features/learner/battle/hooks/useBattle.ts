import { t as tr } from "@/locales/index"
import { useCallback, useEffect, useRef, useState } from "react"
import { ApiError, apiClient } from "@/api/client/apiClient"
import { requestMessage } from "@/hooks/useRemote"

type QuestionRow = {
  id: string
  position: number
  stem: string
  options: { id: string; body: string; position: number }[]
}
type Payload = Record<string, unknown>
const asPayload = (value: unknown): Payload =>
  value !== null && typeof value === "object" ? (value as Payload) : {}
const selectedOptions = (raw: unknown): string[] => {
  try {
    const answer = asPayload(typeof raw === "string" ? (JSON.parse(raw) as unknown) : raw)
    return Array.isArray(answer.selectedOptionIds) ? answer.selectedOptionIds.map(String) : []
  } catch {
    return []
  }
}
export interface BattleSnapshot {
  serverTime: string
  battle: {
    id: string
    status: string
    sequence: number
    round_no: number
    question_count: number
    mode?: string
  }
  participants: { learner_id: string; ready: boolean; score: number; outcome?: string }[]
  question?: {
    id: string
    position: number
    stem: string
    closesAt: string
    options: { id: string; body: string; position: number }[]
  }
  result?: { status: string; effective_status: string; winner_id: string | null }
}
interface Frame {
  type: string
  requestId?: string
  serverTime?: string
  payload?: unknown
}
type PendingAnswer = { position: number; optionId: string; submissionId: string }

export function useBattle() {
  const [connection, setConnection] = useState("DISCONNECTED")
  const [snapshot, setSnapshot] = useState<BattleSnapshot | null>(null)
  const [queued, setQueued] = useState(false)
  const [error, setError] = useState("")
  const [offset, setOffset] = useState(0)
  const [submitted, setSubmitted] = useState<Record<number, string>>({})
  const submittedRef = useRef<Record<number, string>>({})
  submittedRef.current = submitted
  const [pending, setPending] = useState<PendingAnswer | null>(null)
  const socket = useRef<WebSocket | null>(null)
  const activeBattle = useRef("")
  const queueEntry = useRef("")
  const questionsRef = useRef<QuestionRow[]>([])
  const answerRequests = useRef(new Map<string, PendingAnswer>())
  const sequence = useRef(0)

  const command = useCallback((type: string, payload: Record<string, unknown> = {}) => {
    if (socket.current?.readyState !== WebSocket.OPEN) throw new Error(tr("Battle disconnected"))
    const requestId = crypto.randomUUID()
    socket.current.send(JSON.stringify({ type, requestId, payload }))
    return requestId
  }, [])

  const connect = useCallback(async () => {
    if (["CONNECTING", "CONNECTED"].includes(connection)) return
    setConnection("CONNECTING")
    setError("")
    try {
      const ticket = await apiClient.post<{ ticket: string; path: string }>("/realtime/ticket")
      const origin = new URL(import.meta.env.VITE_API_URL ?? "http://localhost:8080/api/v1").origin
      const url = new URL(
        import.meta.env.VITE_REALTIME_WS_URL ?? ticket.path,
        origin.replace(/^http/, "ws"),
      )
      url.searchParams.set("ticket", ticket.ticket)
      const ws = new WebSocket(url)
      socket.current = ws
      ws.onopen = () => {
        setConnection("CONNECTED")
        void (async () => {
          try {
            const active = await apiClient.get<{ battle_id: string }[]>("/battles/me/active")
            if (active[0]?.battle_id) {
              activeBattle.current = active[0].battle_id
              command("battle.snapshot.request", { battleId: activeBattle.current })
              return
            }
            const waiting = await apiClient.get<{ queue_entry_id: string }[]>(
              "/battles/queue/me/active",
            )
            if (waiting[0]?.queue_entry_id) {
              queueEntry.current = waiting[0].queue_entry_id
              setQueued(true)
            }
          } catch {
            // A reconnect should remain usable even if there is no active match to restore.
          }
        })()
      }
      ws.onmessage = (event) => {
        let frame: Frame
        try {
          frame = JSON.parse(String(event.data)) as Frame
        } catch {
          return
        }
        const payload = asPayload(frame.payload)
        if (frame.type === "queue.joined") {
          queueEntry.current = String(payload.queueEntryId ?? "")
          setQueued(payload.status === "QUEUED")
          if (payload.battleId) {
            activeBattle.current = String(payload.battleId)
            command("battle.snapshot.request", { battleId: activeBattle.current })
          }
        } else if (frame.type === "queue.left") {
          queueEntry.current = ""
          setQueued(false)
        } else if (frame.type === "battle.snapshot" || frame.type === "battle.finished") {
          const rawBattle = asPayload(payload.battle ?? payload)
          const id = String(rawBattle.id ?? rawBattle.battleId ?? activeBattle.current)
          if (!id) return
          activeBattle.current = id
          const rows = Array.isArray(rawBattle.questions)
            ? (rawBattle.questions as QuestionRow[])
            : []
          questionsRef.current = rows
          const participants = Array.isArray(payload.participants ?? rawBattle.participants)
            ? ((payload.participants ?? rawBattle.participants) as Payload[])
            : []
          const players = participants.map((p) => ({
            learner_id: String(p.user_id ?? p.userId ?? ""),
            ready: Boolean(p.ready_at ?? p.ready),
            score: Number(p.final_score ?? p.score ?? 0),
            outcome: p.outcome == null ? undefined : String(p.outcome),
          }))
          const completed = frame.type === "battle.finished" || rawBattle.status === "COMPLETED"
          const terminal =
            completed || rawBattle.status === "EXPIRED" || rawBattle.status === "CANCELLED"
          const results = Array.isArray(payload.results) ? (payload.results as Payload[]) : []
          const winnerValue = results.find((r) => r.outcome === "WIN")?.userId
          const winner = winnerValue == null ? null : String(winnerValue)
          const answerRows = Array.isArray(rawBattle.myAnswers)
            ? (rawBattle.myAnswers as Payload[])
            : []
          const restoredAnswers = Object.fromEntries(
            answerRows.flatMap((answer) => {
              const options = selectedOptions(answer.selected_options_json)
              return options.length > 0 ? [[Number(answer.position), options[0]]] : []
            }),
          )
          submittedRef.current = restoredAnswers
          setSubmitted(restoredAnswers)
          const currentPosition = Object.keys(restoredAnswers).length + 1
          const nextQuestion =
            rawBattle.status === "IN_PROGRESS"
              ? rows.find((q) => q.position === currentPosition)
              : undefined
          sequence.current += 1
          setSnapshot({
            serverTime: frame.serverTime ?? new Date().toISOString(),
            battle: {
              id,
              status: terminal ? "FINISHED" : String(rawBattle.status ?? "IN_PROGRESS"),
              sequence: sequence.current,
              round_no: currentPosition,
              question_count: rows.length,
              mode: String(rawBattle.mode ?? "RANKED"),
            },
            participants: players,
            question:
              !terminal && nextQuestion
                ? { ...nextQuestion, closesAt: new Date(Date.now() + 60000).toISOString() }
                : undefined,
            result: terminal
              ? {
                  status: String(rawBattle.status ?? "COMPLETED"),
                  effective_status: String(rawBattle.status ?? "COMPLETED"),
                  winner_id: winner,
                }
              : undefined,
          })
          setQueued(false)
          setOffset(0)
        } else if (frame.type === "battle.answer.accepted" && frame.requestId) {
          const sent = answerRequests.current.get(frame.requestId)
          if (sent) {
            const nextAnswers = { ...submittedRef.current, [sent.position]: sent.optionId }
            submittedRef.current = nextAnswers
            setSubmitted(nextAnswers)
            const nextPosition = Object.keys(nextAnswers).length + 1
            const next = questionsRef.current.find((q) => q.position === nextPosition)
            setSnapshot((current) =>
              current
                ? {
                    ...current,
                    battle: { ...current.battle, round_no: nextPosition },
                    question: next
                      ? { ...next, closesAt: new Date(Date.now() + 60000).toISOString() }
                      : undefined,
                  }
                : current,
            )
            answerRequests.current.delete(frame.requestId)
            setPending(null)
          }
        } else if (frame.type === "battle.finish.waiting") {
          setError(tr("Waiting for the opponent to finish."))
        } else if (frame.type === "error") {
          setError(String(payload.message ?? payload.code ?? tr("Battle command failed")))
          if (frame.requestId) answerRequests.current.delete(frame.requestId)
          setPending(null)
        }
      }
      ws.onerror = () => setError(tr("Battle connection unavailable"))
      ws.onclose = () => setConnection("DISCONNECTED")
    } catch (cause) {
      setConnection("DISCONNECTED")
      setError(cause instanceof ApiError ? requestMessage(cause) : requestMessage(cause))
    }
  }, [command, connection])

  useEffect(() => () => socket.current?.close(), [])
  useEffect(() => {
    if (connection !== "CONNECTED") return
    const timer = window.setInterval(() => {
      try {
        command("heartbeat")
      } catch {
        /* Socket close will update connection state. */
      }
    }, 10_000)
    return () => window.clearInterval(timer)
  }, [command, connection])
  const join = (skillId: string) => {
    setSnapshot(null)
    setSubmitted({})
    submittedRef.current = {}
    questionsRef.current = []
    setPending(null)
    setError("")
    activeBattle.current = ""
    queueEntry.current = ""
    command("queue.join", { mode: "RANKED", skillId })
  }
  const answer = (position: number, optionId: string) => {
    const question = snapshot?.question
    if (!question || !activeBattle.current) return
    const value =
      pending?.position === position
        ? pending
        : { position, optionId, submissionId: crypto.randomUUID() }
    setPending(value)
    const requestId = command("battle.answer.submit", {
      battleId: activeBattle.current,
      questionId: question.id,
      selectedOptionIds: [value.optionId],
      responseMs: 0,
    })
    answerRequests.current.set(requestId, value)
  }
  const finish = () => {
    if (activeBattle.current) command("battle.finish", { battleId: activeBattle.current })
  }
  const ready = () => {
    if (activeBattle.current) command("battle.ready", { battleId: activeBattle.current })
  }
  return {
    connection,
    snapshot,
    queued,
    error,
    offset,
    submitted,
    pending,
    connect,
    join,
    leave: () => {
      if (queueEntry.current) command("queue.leave", { queueEntryId: queueEntry.current })
    },
    ready,
    finish,
    answer,
    refresh: () => {
      if (activeBattle.current)
        command("battle.snapshot.request", { battleId: activeBattle.current })
    },
  }
}
