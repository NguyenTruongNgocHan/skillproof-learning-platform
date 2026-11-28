import { useCallback, useState } from "react"
import { Award, BadgeCheck, Clock3, FileCheck2, Plus, WalletCards } from "lucide-react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { courseApi } from "@/features/shared/course/api/courseApi"
import { certificationApi, type CertificationProgram, type EligibleEnrollment } from "../../../shared/certification/api/certificationApi"
import { useRemote, useAction } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { Field } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"
import "@/features/shared/organization/styles/organizer.css"
import "../../../shared/certification/styles/certification-workspace.css"

type VersionRow = { id: string; label: string; status: string }
const template: Record<string, unknown> = { type: ["VerifiableCredential", "CourseCertificate"], issuer: "SkillProof organization", credentialSubject: { id: "learner" } }

export default function CertificationProgramsPage() {
  useUiLocale()
  const { organization } = useOrganizationContext()
  const orgId = organization?.id ?? ""
  const [versionId, setVersionId] = useState("")
  const [selectedProgram, setSelectedProgram] = useState("")
  const [selectedEnrollment, setSelectedEnrollment] = useState<EligibleEnrollment | null>(null)
  const [metadataUri, setMetadataUri] = useState("")
  const versions = useRemote(useCallback(async () => {
    if (!orgId) return []
    const courses = await courseApi.list(orgId)
    return (await Promise.all(courses.map(async (course) => (await courseApi.versions(course.id)).map((version) => ({
      id: version.id,
      status: version.status,
      label: `${course.title} · v${version.version_no} · ${version.status}`,
    }))))).flat()
  }, [orgId]))
  const programs = useRemote(useCallback(() => orgId ? certificationApi.programs(orgId) : Promise.resolve([]), [orgId]))
  const eligible = useRemote(useCallback(() => selectedProgram ? certificationApi.eligibleEnrollments(selectedProgram) : Promise.resolve([]), [selectedProgram]))
  const action = useAction(async () => {
    await Promise.all([programs.reload(), eligible.reload()])
  })
  const activeProgram = (programs.data ?? []).find((program) => program.id === selectedProgram) ?? null

  async function createProgram() {
    const version = (versions.data ?? []).find((item: VersionRow) => item.id === versionId)
    if (!versionId || version?.status !== "PUBLISHED") return
    if (!window.confirm(tr("Create a certification program for this published course version? Organization and course-level certificate permissions will be checked by the server."))) return
    await action.run(async () => {
      const result = await certificationApi.create(versionId, template)
      await certificationApi.submit(result.programId)
      setSelectedProgram(result.programId)
      setVersionId("")
    }, tr("Certification program submitted for admin review"))
  }

  async function issue() {
    if (!selectedProgram || !selectedEnrollment || !metadataUri.trim()) return
    if (!window.confirm(tr("Queue the certificate for {learner}? A wallet, issuer approval, deadline eligibility and any configured certificate fee will be checked before issuance.", { learner: selectedEnrollment.learner_email }))) return
    await action.run(async () => {
      await certificationApi.issue(selectedProgram, selectedEnrollment.enrollment_id, metadataUri.trim())
      setSelectedEnrollment(null)
      setMetadataUri("")
    }, tr("Certificate issuance queued for chain processing"))
  }

  return <OrganizerSurface title={tr("Certification programs")} description={tr("Submit organization course versions for certificate approval and issue credentials to automatically eligible learners.")}>
    <div className="cert-workspace__intro">
      <article><Award size={19}/><div><strong>{tr("Eligibility is automatic")}</strong><p>{tr("Required lessons, quizzes, assignments and any final assessment determine completion. Learning and certificate deadlines are evaluated from enrollment.")}</p></div></article>
      <article><WalletCards size={19}/><div><strong>{tr("Issuer checks stay enforced")}</strong><p>{tr("The backend verifies the approved issuer, course-scoped permission, learner wallet, chain contract and separately configured fee before it queues a mint.")}</p></div></article>
    </div>

    <ActionNotice {...action} />
    <div className="cert-workspace__grid">
      <section className="sporg-card sporg-form">
        <div className="cert-workspace__section-title"><div><span className="sporg-eyebrow">{tr("PROGRAM SETUP")}</span><h2>{tr("Request an issuance program")}</h2></div><FileCheck2 size={20}/></div>
        <p>{tr("Each published organization course version needs its own admin-approved certification program. Independent courses cannot issue organization certificates.")}</p>
        <RemoteState {...versions} retry={versions.reload} />
        <Field label={tr("Published course version")}><select value={versionId} onChange={(event) => setVersionId(event.target.value)}><option value="">{tr("Choose a published version")}</option>{(versions.data ?? []).filter((row: VersionRow) => row.status === "PUBLISHED").map((row: VersionRow) => <option value={row.id} key={row.id}>{row.label}</option>)}</select></Field>
        <p className="cert-workspace__template-note">{tr("A standard verifiable credential template is attached to the request. Admin review and on-chain issuance remain separate lifecycle steps.")}</p>
        <Button disabled={!versionId || action.busy} onClick={() => void createProgram()}><Plus size={15}/>{tr("Submit program for review")}</Button>
      </section>

      <section className="sporg-card cert-workspace__program-list">
        <div className="cert-workspace__section-title"><div><span className="sporg-eyebrow">{tr("ISSUANCE LIFECYCLE")}</span><h2>{tr("Your program requests")}</h2></div><Button variant="outline" onClick={() => void programs.reload()}>{tr("Refresh")}</Button></div>
        <RemoteState {...programs} retry={programs.reload} />
        {!programs.loading && (programs.data ?? []).length === 0 && <div className="cert-workspace__empty"><FileCheck2 size={24}/><strong>{tr("No certification programs yet")}</strong><span>{tr("Choose a published course version to submit its first program for review.")}</span></div>}
        <div className="cert-workspace__programs">{(programs.data ?? []).map((program: CertificationProgram) => <button type="button" key={program.id} className={`cert-program-row${selectedProgram === program.id ? " is-selected" : ""}`} onClick={() => setSelectedProgram(program.id)}>
          <span className="cert-program-row__icon"><BadgeCheck size={18}/></span><span className="cert-program-row__main"><strong>{program.course_title} · v{program.version_no}</strong><small>{program.status} · {tr("Created")}: {new Date(program.created_at).toLocaleDateString()}</small>{program.decision_reason && <small className="cert-program-row__reason">{tr("Admin decision")}: {program.decision_reason}</small>}</span><span className="cert-program-row__status">{program.status}</span>
        </button>)}</div>
      </section>
    </div>

    {activeProgram?.status === "APPROVED" && <section className="sporg-card cert-workspace__eligible">
      <div className="cert-workspace__section-title"><div><span className="sporg-eyebrow">{tr("APPROVED PROGRAM")}</span><h2>{tr("Eligible learners")}</h2><p>{activeProgram.course_title} · v{activeProgram.version_no}</p></div><Clock3 size={20}/></div>
      <RemoteState {...eligible} retry={eligible.reload} />
      {(eligible.data ?? []).length === 0 && !eligible.loading && <div className="cert-workspace__empty"><strong>{tr("No eligible learners are waiting")}</strong><span>{tr("The system adds learners here after course completion and certificate deadline checks pass.")}</span></div>}
      <div className="cert-workspace__learners">{(eligible.data ?? []).map((row: EligibleEnrollment) => <article key={row.enrollment_id} className={`cert-eligible-row${selectedEnrollment?.enrollment_id === row.enrollment_id ? " is-selected" : ""}`}>
        <div><strong>{row.learner_name}</strong><small>{row.learner_email}</small><small>{tr("Completed")}: {new Date(row.completed_at).toLocaleString()} · {tr("Certificate deadline")}: {row.certification_deadline_at ? new Date(row.certification_deadline_at).toLocaleString() : tr("No deadline")}</small></div>
        <Button variant={selectedEnrollment?.enrollment_id === row.enrollment_id ? "primary" : "outline"} onClick={() => setSelectedEnrollment(row)}>{selectedEnrollment?.enrollment_id === row.enrollment_id ? tr("Selected") : tr("Prepare certificate")}</Button>
      </article>)}</div>
      {selectedEnrollment && <div className="cert-workspace__issue-form"><h3>{tr("Issue for {learner}", { learner: selectedEnrollment.learner_name })}</h3><p>{tr("Enter a public HTTPS or IPFS credential metadata URI. The learner's verified wallet and any separate certificate payment are validated before an on-chain operation is queued.")}</p><Field label={tr("Credential metadata URI")}><input required maxLength={1000} value={metadataUri} onChange={(event) => setMetadataUri(event.target.value)} placeholder="ipfs://… or https://…" /></Field><div><Button disabled={action.busy || !metadataUri.startsWith("https://") && !metadataUri.startsWith("ipfs://")} onClick={() => void issue()}>{tr("Confirm and queue issuance")}</Button><Button variant="outline" onClick={() => { setSelectedEnrollment(null); setMetadataUri("") }}>{tr("Cancel")}</Button></div></div>}
    </section>}
  </OrganizerSurface>
}
