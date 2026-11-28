import { useLocale as useUiLocale, useT } from "@/locales/index"
import { useState } from "react"
import { Link, useSearchParams } from "react-router-dom"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { apiClient } from "@/api/client/apiClient"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import LearnerShell from "@/layouts/LearnerShell"
import { Field } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"

type Kind = "COURSE" | "ORGANIZATION" | "COMMUNITY"
const paths: Record<Kind, string> = { COURSE: "/course-invitations/accept", ORGANIZATION: "/organization-invitations/accept", COMMUNITY: "/community/invitations/accept" }
export default function ActivateAccessPage() {
  useUiLocale()
  const t = useT()
  const [params] = useSearchParams()
  const token = params.get("token") ?? ""
  const suggested = params.get("type")?.toUpperCase()
  const [kind, setKind] = useState<Kind>(suggested && suggested in paths ? suggested as Kind : "COURSE")
  const { user } = useAuth()
  const [done, setDone] = useState(false)
  const action = useAction()
  return <LearnerShell><section className="sporg"><h1>{t("Accept an invitation")}</h1><ActionNotice {...action} />
    {done ? <p role="status">{t("Invitation accepted. You can now open the related workspace or course.")}</p> : !user ? <div className="sporg-card"><p>{t("Sign in with the invited account before accepting access.")}</p><Link to={`/login?returnTo=${encodeURIComponent(window.location.pathname + window.location.search)}`}>{t("Sign in")}</Link></div> : <form className="sporg-card sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(async () => { await apiClient.post(paths[kind], { token }); setDone(true) }, t("Invitation accepted")) }}>
      <Field label={t("Invitation type")}><select value={kind} onChange={(event) => setKind(event.target.value as Kind)}><option value="COURSE">{t("Course")}</option><option value="ORGANIZATION">{t("Organization membership")}</option><option value="COMMUNITY">{t("Community content")}</option></select></Field>
      {!token && <p className="adm-error">{t("Invitation token is missing from the link.")}</p>}
      <p>{t("The backend accepts invitations only for an authenticated account. Account activation through an invitation is not exposed.")}</p>
      <Button type="submit" disabled={!token || action.busy}>{t("Accept invitation")}</Button>
      <small>{t("Acceptance endpoint")}: POST /api/v1{paths[kind]}</small>
    </form>}
  </section></LearnerShell>
}
