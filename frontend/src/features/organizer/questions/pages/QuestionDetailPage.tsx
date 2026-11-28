import { useCallback } from "react"
import { Link, useParams } from "react-router-dom"
import { WorkspacePage } from "@/components/workspace/WorkspacePage"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { apiClient } from "@/api/client/apiClient"
import { useT } from "@/locales/index"

type Option = { id: string; body: string; position: number }
type Question = { question_version_id?: string; version_id?: string; id?: string; stem: string; difficulty: string }
export default function QuestionDetailPage() {
  const t = useT()
  const { questionId = "" } = useParams()
  const remote = useRemote(useCallback(async () => {
    const [options, questions] = await Promise.all([
      apiClient.get<Option[]>(`/question-versions/${encodeURIComponent(questionId)}/options`),
      apiClient.get<Question[]>(`/questions?limit=100`),
    ])
    const question = questions.find((row) => String(row.question_version_id ?? row.version_id ?? row.id) === questionId)
    return { options, question }
  }, [questionId]))
  return <WorkspacePage title={t("Question version")}>
    <div className="freeze-path"><Link to="/organizer/questions">{t("Shared question pool")}</Link><span>/</span><span>{questionId}</span></div>
    <RemoteState {...remote} retry={remote.reload} />
    <section className="sporg-card"><div className="sporg-row"><strong>{remote.data?.question?.difficulty}</strong><span className="sporg-tag">{t("Question version")}</span></div><h2>{remote.data?.question?.stem ?? questionId}</h2><h3>{t("Answer options")}</h3><ol>{remote.data?.options.slice().sort((a, b) => a.position - b.position).map((option) => <li key={option.id}>{option.body}</li>)}</ol></section>
  </WorkspacePage>
}
