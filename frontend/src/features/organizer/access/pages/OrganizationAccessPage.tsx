import { useCallback, useMemo, useState } from "react"
import { t as tr, useLocale as useUiLocale, useT, date } from "@/locales/index"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { courseApi } from "@/features/shared/course/api/courseApi"
import { apiClient } from "@/api/client/apiClient"
import { useRemote, useAction } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { Field, Status, Empty } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"

interface AccessRequest { id: string; learner_id?: string; learner_name?: string; status: string; created_at: string }
const e = encodeURIComponent
export default function OrganizationAccessPage() {
  useUiLocale()
  const t = useT()
  const { organization, grants } = useOrganizationContext()
  const org = organization?.id ?? ""
  const courses = useRemote(useCallback(async () => {
    if (!org || !grants.includes("MANAGE_CONTENT")) return []
    const rows = await courseApi.list(org)
    const versions = await Promise.all(rows.map(async (course) => {
      const published = (await courseApi.versions(course.id)).filter((version) => version.status === "PUBLISHED")
      return Promise.all(published.map(async (version) => ({
        id: version.id,
        label: `${course.title} · v${version.version_no}`,
        accessMode: (await courseApi.outline(version.id)).offer.accessMode,
      })))
    }))
    return versions.flat()
  }, [org, grants]))
  const [versionId, setVersionId] = useState("")
  const selected = useMemo(() => courses.data?.find((version) => version.id === versionId), [courses.data, versionId])
  const requests = useRemote(useCallback(() => selected?.accessMode === "RESTRICTED" ? apiClient.get<AccessRequest[]>(`/course-versions/${e(versionId)}/access-requests`) : Promise.resolve([]), [selected, versionId]))
  const action = useAction(requests.reload)
  const [email, setEmail] = useState("")
  const [inviteToken, setInviteToken] = useState("")
  const [reason, setReason] = useState("")
  const [notice, setNotice] = useState("")
  return <OrganizerSurface title={tr("Learner access")} description={tr("Review access requests for restricted courses and invite learners to invite-only courses.")} authority="MANAGE_CONTENT">
    <RemoteState {...courses} retry={courses.reload} />
    <ActionNotice {...action} />
    <section className="sporg-card sporg-form">
      <h2>{t("Choose a published course version")}</h2>
      <Field label={t("Course version")}><select value={versionId} onChange={(event) => { setVersionId(event.target.value); setNotice(""); setInviteToken("") }}><option value="">{t("Select a course version")}</option>{courses.data?.map((version) => <option key={version.id} value={version.id}>{version.label} · {t(version.accessMode)}</option>)}</select></Field>
      {selected && <p>{t("Access mode")}: <strong>{t(selected.accessMode)}</strong></p>}
      {selected?.accessMode === "RESTRICTED" && <>
        <h3>{t("Pending access requests")}</h3><RemoteState {...requests} retry={requests.reload} />
        {requests.data?.length === 0 && <Empty title={t("No access requests for this course version")} />}
        {requests.data?.map((request) => <article className="sporg-row" key={request.id}>
          <div><strong>{request.learner_name || request.learner_id || request.id}</strong><small>{date(request.created_at)}</small><Status value={request.status} /></div>
          {request.status === "PENDING" && <div className="sporg-actions"><Button disabled={action.busy} onClick={() => void action.run(() => apiClient.post(`/course-access-requests/${e(request.id)}/decision`, { approved: true, reason: reason.trim() || undefined }), t("Access request approved"))}>{t("Approve")}</Button><Button variant="outline" disabled={action.busy} onClick={() => void action.run(() => apiClient.post(`/course-access-requests/${e(request.id)}/decision`, { approved: false, reason: reason.trim() || undefined }), t("Access request declined"))}>{t("Decline")}</Button></div>}
        </article>)}
        <Field label={t("Decision note (optional)")}><Input value={reason} onChange={(event) => setReason(event.target.value)} maxLength={10000} /></Field>
      </>}
      {selected?.accessMode === "INVITE_ONLY" && <form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(async () => { const result = await apiClient.post<{ token: string; expiresAt: string }>(`/course-versions/${e(versionId)}/invitations`, { email: email.trim() }); setInviteToken(result.token); setNotice(t("Invitation expires at {date}", { date: date(result.expiresAt) })); setEmail("") }, t("Course invitation created")) }}>
        <Field label={t("Learner email")}><Input type="email" required value={email} onChange={(event) => setEmail(event.target.value)} /></Field><Button type="submit" disabled={action.busy}>{t("Create invitation")}</Button>
        {inviteToken && <div className="sporg-success"><p>{notice}</p><p>{t("Share this one-time token with the learner. They must sign in using the invited email.")}</p><code>{inviteToken}</code><p>{t("Acceptance endpoint: POST /api/v1/course-invitations/accept")}</p></div>}
      </form>}
      {selected && selected.accessMode === "PUBLIC" && <p>{t("This published course is publicly enrollable; use the course sales and enrollment controls to change access policy.")}</p>}
      {!selected && <p>{t("Restricted course requests and invite-only access are supported here. Bulk access grants, resource grants and grant revocation are not exposed by the current backend.")}</p>}
    </section>
  </OrganizerSurface>
}
