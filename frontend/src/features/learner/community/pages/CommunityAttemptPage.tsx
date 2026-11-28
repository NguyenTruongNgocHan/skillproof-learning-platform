import { useCallback, useEffect, useState } from "react"
import { Link, useParams, useSearchParams } from "react-router-dom"
import { apiClient } from "@/api/client/apiClient"
import { WorkspacePage } from "@/components/workspace/WorkspacePage"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import { useT } from "@/locales/index"
import { communityApi } from "../api/communityApi"

export default function CommunityAttemptPage() {
  const t = useT()
  const { id = "" } = useParams()
  const [params] = useSearchParams()
  const contentId = params.get("content") ?? ""
  const detail = useRemote(useCallback(() => contentId ? communityApi.detail(contentId) : Promise.reject(new Error("Missing community content id.")), [contentId]))
  const [answers, setAnswers] = useState<Record<string, string[]>>({})
  const [score, setScore] = useState<number | null>(null)
  const [submitted, setSubmitted] = useState(false)
  const action = useAction()
  const questions = detail.data?.questions ?? []

  useEffect(() => { setAnswers({}); setScore(null); setSubmitted(false) }, [id, contentId])

  async function saveAnswer(questionVersionId: string, selectedOptionIds: string[]) {
    await apiClient.post(`/community/attempts/${encodeURIComponent(id)}/answers`, { questionVersionId, selectedOptionIds })
    setAnswers((current) => ({ ...current, [questionVersionId]: selectedOptionIds }))
  }

  return <WorkspacePage title={detail.data?.title ?? t("Community practice")}>
    <RemoteState {...detail} retry={detail.reload} />
    <ActionNotice {...action} />
    {detail.data && <>
      {submitted ? <section className="sporg-card"><h2>{t("Practice submitted")}</h2><p>{t("Score")}: {score ?? 0}%</p><Link to="/app/community">{t("Back to community")}</Link></section> : <>
        {questions.map((question, index) => <section className="sporg-card" key={question.question_version_id}>
          <h2>{index + 1}. {question.stem}</h2>
          <div className="freeze-options">{question.options.map((option) => {
            const selected = answers[question.question_version_id]?.includes(option.id) ?? false
            return <label className="freeze-option" key={option.id}><input type="checkbox" checked={selected} disabled={action.busy} onChange={(event) => {
              const current = answers[question.question_version_id] ?? []
              const next = event.target.checked ? [...current, option.id] : current.filter((id) => id !== option.id)
              void action.run(() => saveAnswer(question.question_version_id, next), t("Answer saved"))
            }} />{option.body}</label>
          })}</div>
        </section>)}
        <Button disabled={action.busy || questions.length === 0} onClick={() => void action.run(async () => {
          const result = await apiClient.post<{ scorePercent: number }>(`/community/attempts/${encodeURIComponent(id)}/submit`)
          setScore(result.scorePercent); setSubmitted(true)
        }, t("Practice submitted"))}>{t("Submit practice")}</Button>
      </>}
    </>}
  </WorkspacePage>
}
