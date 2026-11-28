import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback } from "react"
import { quizApi } from "../api/quizApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"

export function QuestionHistory({ questionId }: { questionId: string }) {
  useUiLocale()
  const history = useRemote(useCallback(() => quizApi.versions(questionId), [questionId]))
  return (
    <section className="sporg-card">
      <h3>{tr("Question revision history")}</h3>
      <p>{tr("Question")}: <code>{questionId}</code></p>
      <RemoteState {...history} retry={history.reload} />
      {!history.loading && !history.error && history.data?.length === 0 && <p>{tr("No approved revisions yet.")}</p>}
      {history.data && history.data.length > 0 && <ol>
        {history.data.map((version) => <li key={version.id}>
          <strong>{tr("Version {number}", { number: version.versionNo })}</strong>
          <span> · {version.status}</span>
          <p>{version.stem}</p>
          <small>{version.createdAt ? new Date(version.createdAt).toLocaleString() : "—"}</small>
        </li>)}
      </ol>}
    </section>
  )
}
