import { useCallback, useState } from "react"
import { Link } from "react-router-dom"
import { WorkspacePage, Empty } from "@/components/workspace/WorkspacePage"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import Input from "@/components/ui/Input"
import { useT } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import Button from "@/components/ui/Button"

type Question = { question_id?: string; question_version_id?: string; id?: string; version_id?: string; stem: string; difficulty: string; version_no?: number }
export default function QuestionBankPage() {
  const t = useT()
  const [query, setQuery] = useState("")
  const [difficulty, setDifficulty] = useState("")
  const remote = useRemote(useCallback(async () => {
    const params = new URLSearchParams({ limit: "100" })
    if (query.trim()) params.set("q", query.trim())
    if (difficulty) params.set("difficulty", difficulty)
    return apiClient.get<Question[]>(`/questions?${params}`)
  }, [query, difficulty]))
  return <WorkspacePage title={t("Shared question pool")} actions={<Link className="sporg-button" to="/organizer/question-contributions">{t("Contribute a question")}</Link>}>
    <p>{t("This is the single system-wide question pool. Only approved public questions are listed; question versions remain stable for historical attempts.")}</p>
    <div className="sporg-toolbar"><Input label={t("Search questions")} value={query} onChange={(event) => setQuery(event.target.value)} /><label>{t("Difficulty")}<select value={difficulty} onChange={(event) => setDifficulty(event.target.value)}><option value="">{t("All levels")}</option>{["VERY_EASY", "EASY", "MEDIUM", "HARD", "VERY_HARD"].map((value) => <option key={value} value={value}>{t(value)}</option>)}</select></label><Button variant="outline" onClick={remote.reload}>{t("Search")}</Button></div>
    <RemoteState {...remote} retry={remote.reload} />
    {!remote.loading && remote.data?.length === 0 && <Empty title={t("No public questions found")} />}
    <div className="sporg-grid">{remote.data?.map((question) => {
      const versionId = String(question.question_version_id ?? question.version_id ?? question.id ?? "")
      return <article className="sporg-card" key={versionId}><div className="sporg-row"><strong>{question.difficulty}</strong><span className="sporg-tag">v{question.version_no ?? 1}</span></div><p>{question.stem}</p><Link to={`/organizer/questions/global/${encodeURIComponent(versionId)}`}>{t("View question")}</Link></article>
    })}</div>
  </WorkspacePage>
}
