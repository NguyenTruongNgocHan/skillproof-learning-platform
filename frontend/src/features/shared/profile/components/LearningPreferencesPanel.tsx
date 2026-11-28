import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { Check, ShieldCheck } from "lucide-react"
import { useEffect, useState } from "react"
import { learnerDiscoveryApi } from "@/features/learner/discovery/api/learnerDiscoveryApi"
import type { LearnerDiscoveryProfile, ProfileVisibility } from "@/features/learner/discovery/types/learnerDiscovery.types"
import Button from "@/components/ui/Button"

export default function LearningPreferencesPanel() {
  useUiLocale()
  const [profile, setProfile] = useState<LearnerDiscoveryProfile | null>(null)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState("")
  const [error, setError] = useState("")
  useEffect(() => { learnerDiscoveryApi.get().then(setProfile).catch((cause) => setError(cause instanceof Error ? cause.message : tr("Unable to load your talent profile."))) }, [])
  async function save() {
    if (!profile || busy) return
    setBusy(true); setError(""); setMessage("")
    try { setProfile(await learnerDiscoveryApi.update({ headline: profile.headline, bio: profile.bio, visibility: profile.visibility, summary: profile.summary, showCourses: profile.showCourses, showSkills: profile.showSkills, showCertificates: profile.showCertificates, showBattle: profile.showBattle, allowOrganizationContact: profile.allowOrganizationContact })); setMessage(tr("Privacy settings saved.")) }
    catch (cause) { setError(cause instanceof Error ? cause.message : tr("Unable to save your talent profile.")) }
    finally { setBusy(false) }
  }
  if (!profile && !error) return <div className="learner-state" role="status">{tr("Loading your profile…")}</div>
  if (!profile) return <p className="learner-inline-error" role="alert">{error}</p>
  const update = (patch: Partial<LearnerDiscoveryProfile>) => setProfile((current) => current ? { ...current, ...patch } : current)
  const toggles: [keyof LearnerDiscoveryProfile, string][] = [["showCourses", "Show my courses"], ["showSkills", "Show my skills"], ["showCertificates", "Show my certificates"], ["showBattle", "Show battle results"], ["allowOrganizationContact", "Allow organizations to contact me"]]
  return <div className="preference-editor">
    <div className="preference-editor__intro"><ShieldCheck size={20}/><div><strong>{tr("Control what organizations and other learners can discover.")}</strong><p>{tr("These settings update your talent profile. Your private account details remain private.")}</p></div></div>
    <label className="profile-field">{tr("Profile visibility")}<select value={profile.visibility} onChange={(event) => update({ visibility: event.target.value as ProfileVisibility })}><option value="PRIVATE">{tr("Private")}</option><option value="DISCOVERABLE">{tr("Discoverable to organizations")}</option><option value="PUBLIC">{tr("Public")}</option></select></label>
    <label className="profile-field">{tr("Headline")}<input maxLength={160} value={profile.headline ?? ""} onChange={(event) => update({ headline: event.target.value || null })}/></label>
    <label className="profile-field">{tr("Public summary")}<textarea maxLength={2000} value={profile.summary ?? ""} onChange={(event) => update({ summary: event.target.value || null })}/></label>
    <label className="profile-field">{tr("Bio")}<textarea maxLength={2000} value={profile.bio ?? ""} onChange={(event) => update({ bio: event.target.value || null })}/></label>
    <div className="preference-editor__interests">{toggles.map(([key, label]) => <label className="preference-editor__toggle" key={key}><input type="checkbox" checked={Boolean(profile[key])} onChange={(event) => update({ [key]: event.target.checked })}/><span><strong>{tr(label)}</strong></span></label>)}</div>
    {error && <p className="learner-inline-error" role="alert">{error}</p>}{message && <p className="profile-hub__success"><Check size={15}/> {message}</p>}
    <Button disabled={busy} onClick={() => void save()}>{tr(busy ? "Saving…" : "Save privacy settings")}</Button>
  </div>
}
