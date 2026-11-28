import { useCallback, useState } from "react"
import { apiClient } from "@/api/client/apiClient"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Field, Facts, Status, Empty } from "@/components/workspace/WorkspacePage"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { useT } from "@/locales/index"

interface TalentRow { userId: string; displayName: string; headline?: string | null; summary?: string | null; skills?: unknown[] }
interface TalentProfile extends TalentRow { bio?: string | null; courses?: unknown[]; certificates?: unknown[]; battle?: unknown }
const e = encodeURIComponent
const asRows = (value: unknown): TalentRow[] => Array.isArray(value) ? value.map((row) => {
  const item = row as Record<string, unknown>
  return { userId: String(item.userId ?? item.user_id ?? ""), displayName: String(item.displayName ?? item.display_name ?? "Learner"), headline: (item.headline ?? null) as string | null, summary: (item.summary ?? null) as string | null, skills: Array.isArray(item.skills) ? item.skills : [] }
}).filter((row) => row.userId) : []

export default function TalentPage() {
  const t = useT()
  const { organization, can } = useOrganizationContext()
  const org = organization?.id ?? ""
  const [query, setQuery] = useState("")
  const [offset, setOffset] = useState(0)
  const people = useRemote(useCallback(async () => {
    if (!org) return []
    const params = new URLSearchParams({ limit: "30", offset: String(offset) })
    if (query.trim()) params.set("q", query.trim())
    return asRows(await apiClient.get<unknown>(`/discovery/talent?${params}`))
  }, [org, query, offset]))
  const [selected, setSelected] = useState<TalentRow | null>(null)
  const profile = useRemote(useCallback(() => selected ? apiClient.get<TalentProfile>(`/discovery/talent/${e(selected.userId)}`) : Promise.resolve(null), [selected]))
  const [message, setMessage] = useState("")
  const [connectionId, setConnectionId] = useState("")
  const action = useAction()
  return <WorkspacePage title={t("Talent discovery")}>
    <p>{t("Discover learner profiles that have opted in to organization discovery.")}</p>
    <form className="sporg-toolbar" onSubmit={(event) => { event.preventDefault(); setOffset(0); void people.reload() }}>
      <Input label={t("Search learners")} value={query} onChange={(event) => { setQuery(event.target.value); setOffset(0) }} />
      <Button type="submit" variant="outline">{t("Search")}</Button>
    </form>
    <RemoteState {...people} retry={people.reload} />
    <ActionNotice {...action} />
    <div className="freeze-grid">{people.data?.map((person) => <article className="sporg-card" key={person.userId}>
      <h2>{person.displayName}</h2><p>{person.headline || person.summary || t("Learner profile")}</p>
      <Button variant="outline" onClick={() => { setSelected(person); setMessage(""); setConnectionId("") }}>{t("View profile")}</Button>
    </article>)}</div>
    {people.data?.length === 0 && <Empty title={t("No discoverable profiles match this search")} />}
    <div className="sporg-actions"><Button variant="outline" disabled={offset === 0} onClick={() => setOffset((value) => Math.max(0, value - 30))}>{t("Previous")}</Button><Button variant="outline" disabled={(people.data?.length ?? 0) < 30} onClick={() => setOffset((value) => value + 30)}>{t("Next")}</Button></div>
    {selected && <WorkspaceDialog title={selected.displayName} close={() => setSelected(null)}>
      <RemoteState {...profile} retry={profile.reload} />
      {profile.data && <>
        <p>{profile.data.headline}</p><p>{profile.data.bio || profile.data.summary}</p>
        <Facts items={[[t("Skills shared"), profile.data.skills?.length ?? 0], [t("Courses shared"), profile.data.courses?.length ?? 0], [t("Certificates shared"), profile.data.certificates?.length ?? 0]]} />
        {profile.data.skills?.map((skill, index) => <div className="sporg-row" key={index}>{JSON.stringify(skill)}</div>)}
        {profile.data.courses?.map((course, index) => <div className="sporg-row" key={index}>{JSON.stringify(course)}</div>)}
        {profile.data.certificates?.map((certificate, index) => <div className="sporg-row" key={index}>{JSON.stringify(certificate)}</div>)}
        {profile.data.battle != null && <div className="sporg-row"><Status value="BATTLE PROFILE SHARED" />{JSON.stringify(profile.data.battle)}</div>}
      </>}
      {can("TALENT_CONTACT") && <form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(async () => { const result = await apiClient.post<{ connectionId: string }>(`/organizations/${e(org)}/learner-connections`, { learnerId: selected.userId, message: message.trim() }); setConnectionId(result.connectionId) }, t("Contact request sent")) }}>
        <Field label={t("Contact message")}><textarea required maxLength={2000} value={message} onChange={(event) => setMessage(event.target.value)} /></Field>
        <Button type="submit" disabled={!message.trim() || action.busy || Boolean(connectionId)}>{t("Request contact")}</Button>
        {connectionId && <p>{t("Connection request ID: {id}", { id: connectionId })}</p>}
      </form>}
      <ActionNotice {...action} />
    </WorkspaceDialog>}
  </WorkspacePage>
}
