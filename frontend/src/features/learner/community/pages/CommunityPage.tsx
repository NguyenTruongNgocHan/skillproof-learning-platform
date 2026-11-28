import { useCallback, useState } from "react"
import { useNavigate } from "react-router-dom"
import { apiClient } from "@/api/client/apiClient"
import { useRemote, useAction } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { WorkspacePage, Field, Empty } from "@/components/workspace/WorkspacePage"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { useT } from "@/locales/index"
import CommunityDetailDialog from "../components/CommunityDetailDialog"
type Content = { id: string; title: string; content_type: string; visibility: string; access_price_minor: number; revision_id: string; revision_no: number }
type Question = { id: string; version_id: string; stem: string; version_no: number }
export default function CommunityPage() {
  const t = useT(), navigate = useNavigate()
  const [query, setQuery] = useState(""), [create, setCreate] = useState(false), [selected, setSelected] = useState<string[]>([]), [report, setReport] = useState<Content | null>(null), [detailId, setDetailId] = useState<string | null>(null), [reason, setReason] = useState("")
  const remote = useRemote(useCallback(() => apiClient.get<Content[]>(`/community/content?${new URLSearchParams({ q: query, limit: "50" })}`), [query]))
  const questions = useRemote(useCallback(async () => { const rows = await apiClient.get<Record<string, unknown>[]>("/questions?limit=100"); return rows.map((r) => ({ id: String(r.question_id ?? r.id), version_id: String(r.question_version_id ?? r.version_id ?? r.id), stem: String(r.stem ?? ""), version_no: Number(r.version_no ?? 1) })) as Question[] }, []))
  const action = useAction(remote.reload)
  const [form, setForm] = useState({ title: "", body: "", contentType: "QUIZ", visibility: "PUBLIC", accessPriceMinor: 0 })
  async function beginPractice(content: Content) {
    const response = await apiClient.post<{ attemptId: string }>(`/community/content/${encodeURIComponent(content.id)}/attempts`)
    navigate(`/app/community/attempts/${response.attemptId}?content=${encodeURIComponent(content.id)}`)
  }
  return <WorkspacePage title={t("Community")} actions={<Button onClick={() => setCreate(true)}>{t("Create practice")}</Button>}>
    <p>{t("Explore public community practice and quizzes contributed by learners and course authors.")}</p>
    <div className="sporg-toolbar"><Input label={t("Search community content")} value={query} onChange={(e) => setQuery(e.target.value)} /></div>
    <ActionNotice {...action} /><RemoteState {...remote} retry={remote.reload} />
    {!remote.loading && remote.data?.length === 0 && <Empty title={t("No community practices")} />}
    <div className="freeze-grid">{remote.data?.map((item) => <article className="sporg-card" key={item.id}>
      <div className="sporg-row"><h2>{item.title}</h2><span className="sporg-tag">{item.content_type}</span></div>
      <p>{t("Revision {number}", { number: item.revision_no })} · {item.visibility} · {item.access_price_minor ? `${item.access_price_minor.toLocaleString()} ₫` : t("Free")}</p>
      <div className="sporg-actions"><Button onClick={() => void action.run(() => beginPractice(item), t("Practice opened"))}>{t("Start practice")}</Button><Button variant="outline" onClick={() => setDetailId(item.id)}>{t("Details and feedback")}</Button><Button variant="outline" onClick={() => { setReport(item); setReason("") }}>{t("Report")}</Button></div>
    </article>)}</div>
    {create && <WorkspaceDialog title={t("Create practice")} busy={action.busy} close={() => setCreate(false)}>
      <RemoteState {...questions} retry={questions.reload} />
      <form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(async () => {
        if (form.contentType === "QUIZ" && selected.length === 0) throw new Error("Add at least one approved question.")
        const created = await apiClient.post<{ contentId: string }>("/community/content", form)
        const revision = await apiClient.post<{ revisionId: string }>(`/community/content/${created.contentId}/revisions`, { body: form.body })
        for (let i = 0; i < selected.length; i++) await apiClient.post(`/community/revisions/${revision.revisionId}/questions`, { questionVersionId: selected[i], position: i + 1, points: 1 })
        await apiClient.post(`/community/content/${created.contentId}/revisions/${revision.revisionId}/submit`)
        setCreate(false); setSelected([]); setForm({ title: "", body: "", contentType: "QUIZ", visibility: "PUBLIC", accessPriceMinor: 0 }); await remote.reload()
      }, t("Practice submitted for review.")) }}>
        <Input label={t("Title")} required maxLength={200} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
        <Field label={t("Content type")}><select value={form.contentType} onChange={(e) => setForm({ ...form, contentType: e.target.value })}><option value="QUIZ">Quiz</option><option value="PRACTICE">Practice</option><option value="ARTICLE">Article</option><option value="DISCUSSION">Discussion</option></select></Field>
        <Field label={t("Visibility")}><select value={form.visibility} onChange={(e) => setForm({ ...form, visibility: e.target.value })}><option value="PUBLIC">Public</option><option value="PRIVATE">Private</option><option value="INVITE_ONLY">Invite only</option><option value="PAID">Paid</option></select></Field>
        {form.visibility === "PAID" && <Input label={t("Access price (minor units)")} type="number" min={1} value={form.accessPriceMinor} onChange={(e) => setForm({ ...form, accessPriceMinor: Number(e.target.value) })} />}
        <Field label={t("Description / instructions")}><textarea required maxLength={200000} value={form.body} onChange={(e) => setForm({ ...form, body: e.target.value })} /></Field>
        <Field label={t("Question versions from shared pool")}><div className="sporg-form">{questions.data?.map((q) => <label className="sporg-checkbox" key={q.version_id}><input type="checkbox" checked={selected.includes(q.version_id)} onChange={(e) => setSelected(e.target.checked ? [...selected, q.version_id] : selected.filter((id) => id !== q.version_id))} />{q.stem}</label>)}</div></Field>
        <Button type="submit" disabled={action.busy || !form.title.trim() || !form.body.trim()}>{t("Submit for review")}</Button><ActionNotice {...action} />
      </form>
    </WorkspaceDialog>}
    {report && <WorkspaceDialog title={t("Report practice")} busy={action.busy} close={() => setReport(null)}><form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(async () => { await apiClient.post("/community/reports", { contentId: report.id, reasonCode: reason.trim().slice(0, 40) }); setReport(null) }, t("Report submitted")) }}><Field label={t("Reason code")}><Input required maxLength={40} value={reason} onChange={(e) => setReason(e.target.value)} /></Field><Button type="submit" disabled={action.busy || !reason.trim()}>{t("Submit report")}</Button></form></WorkspaceDialog>}
    {detailId && <CommunityDetailDialog contentId={detailId} close={() => setDetailId(null)} />}
  </WorkspacePage>
}
