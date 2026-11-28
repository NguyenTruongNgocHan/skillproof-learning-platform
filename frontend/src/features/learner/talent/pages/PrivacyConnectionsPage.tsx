import { t as tr, useLocale as useUiLocale, useT, date } from "@/locales/index"
import { useCallback, useEffect, useState } from "react"
import { apiClient } from "@/api/client/apiClient"
import { learnerDiscoveryApi } from "@/features/learner/discovery/api/learnerDiscoveryApi"
import type { LearnerDiscoveryProfile } from "@/features/learner/discovery/types/learnerDiscovery.types"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Field, Status, Empty } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"

interface Connection { id: string; organization_id: string; organization_name: string; message?: string | null; status: string; created_at: string }
const toggles: [keyof LearnerDiscoveryProfile, string][] = [["showCourses", "Show my courses"], ["showSkills", "Show my skills"], ["showCertificates", "Show my certificates"], ["showBattle", "Show battle results"], ["allowOrganizationContact", "Allow organizations to contact me"]]
export default function PrivacyConnectionsPage() {
  useUiLocale()
  const t = useT()
  const remote = useRemote(useCallback(() => apiClient.get<Connection[]>("/me/organization-connections"), []))
  const [profile, setProfile] = useState<LearnerDiscoveryProfile | null>(null)
  const [profileError, setProfileError] = useState("")
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState("")
  const action = useAction(remote.reload)
  useEffect(() => { void learnerDiscoveryApi.get().then(setProfile).catch((cause) => setProfileError(cause instanceof Error ? cause.message : tr("Unable to load privacy settings."))) }, [])
  const update = (patch: Partial<LearnerDiscoveryProfile>) => setProfile((current) => current ? { ...current, ...patch } : current)
  async function save() {
    if (!profile || busy) return
    setBusy(true); setError(""); setSaved(false)
    try { setProfile(await learnerDiscoveryApi.update(profile)); setSaved(true) }
    catch (cause) { setError(cause instanceof Error ? cause.message : tr("Unable to save privacy settings.")) }
    finally { setBusy(false) }
  }
  return <WorkspacePage title={t("Privacy and connections")}>
    <p>{t("Manage what can be discovered and respond to organization connection requests.")}</p>
    <section className="sporg-card sporg-form"><h2>{t("Discovery profile and consent")}</h2>
      {!profile && !profileError && <p role="status">{t("Loading privacy settings…")}</p>}
      {profileError && <p className="adm-error" role="alert">{profileError}</p>}
      {profile && <>
        <Field label={t("Profile visibility")}><select value={profile.visibility} onChange={(event) => update({ visibility: event.target.value as LearnerDiscoveryProfile["visibility"] })}><option value="PRIVATE">{t("Private")}</option><option value="DISCOVERABLE">{t("Discoverable to organizations")}</option><option value="PUBLIC">{t("Public")}</option></select></Field>
        <Field label={t("Headline")}><input maxLength={160} value={profile.headline ?? ""} onChange={(event) => update({ headline: event.target.value || null })} /></Field>
        <Field label={t("Public summary")}><textarea maxLength={2000} value={profile.summary ?? ""} onChange={(event) => update({ summary: event.target.value || null })} /></Field>
        <Field label={t("Bio")}><textarea maxLength={2000} value={profile.bio ?? ""} onChange={(event) => update({ bio: event.target.value || null })} /></Field>
        {toggles.map(([key, label]) => <label className="preference-editor__toggle" key={key}><input type="checkbox" checked={Boolean(profile[key])} onChange={(event) => update({ [key]: event.target.checked })} /><span>{t(label)}</span></label>)}
        {error && <p className="adm-error" role="alert">{error}</p>}{saved && <p role="status">{t("Privacy settings saved")}</p>}
        <Button disabled={busy} onClick={() => void save()}>{t(busy ? "Saving…" : "Save privacy settings")}</Button>
      </>}
    </section>
    <section className="sporg-card"><h2>{t("Organization connection requests")}</h2><RemoteState {...remote} retry={remote.reload} />
      {remote.data?.length === 0 && <Empty title={t("No organization connection requests")} />}
      {remote.data?.map((connection) => <article className="sporg-row" key={connection.id}>
        <div><strong>{connection.organization_name}</strong><p>{connection.message}</p><small>{date(connection.created_at)}</small></div><Status value={connection.status} />
        {connection.status === "PENDING" && <div className="sporg-actions">{(["ACCEPTED", "DECLINED"] as const).map((decision) => <Button key={decision} variant={decision === "ACCEPTED" ? "primary" : "outline"} disabled={action.busy} onClick={() => void action.run(() => apiClient.post(`/organization-connections/${encodeURIComponent(connection.id)}/decision`, { decision }), t("Connection decision saved"))}>{t(decision === "ACCEPTED" ? tr("Accept") : tr("Decline"))}</Button>)}</div>}
        {connection.status === "ACCEPTED" && <Button variant="outline" disabled={action.busy} onClick={() => void action.run(() => apiClient.post(`/organization-connections/${encodeURIComponent(connection.id)}/decision`, { decision: "REVOKED" }), t("Connection revoked"))}>{t("Revoke connection")}</Button>}
      </article>)}<ActionNotice {...action} />
    </section>
  </WorkspacePage>
}
