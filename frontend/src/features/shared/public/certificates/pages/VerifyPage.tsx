import { useCallback, useState } from "react"
import { useNavigate, useParams } from "react-router-dom"
import { apiClient } from "@/api/client/apiClient"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { Facts, Field, Status } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"
import { useT, date } from "@/locales/index"
export interface Verification {
  credentialId: string
  courseTitle: string
  organizationName: string
  issuedAt: string
  expiresAt?: string | null
  certificateStatus: string
  verificationStatus: string
  valid: boolean
  revokedAt?: string
  proofStatus: string
  credentialHash?: string
  chainId?: number
  contractAddress?: string
  tokenId?: number
  metadataUri?: string
  anchoredAt?: string
}
export function VerificationPanel({ serial }: { serial: string }) {
  const t = useT()
  const remote = useRemote(
    useCallback(
      () =>
        apiClient.get<Verification>(`/public/certificates/${encodeURIComponent(serial)}`),
      [serial],
    ),
  )
  return (
    <>
      <RemoteState {...remote} retry={remote.reload} />
      {remote.data && (
        <section className="sporg-card">
          <Status value={remote.data.verificationStatus} />
          <h2>{remote.data.courseTitle}</h2>
          <p>{remote.data.valid ? t("This credential is valid and its on-chain proof is confirmed.") : t("This credential is not currently verified.")}</p>
          <Facts
            items={[
              [t("Issuer organization"), remote.data.organizationName],
              [t("Credential ID"), remote.data.credentialId],
              [t("Certificate status"), <Status value={remote.data.certificateStatus} />],
              [t("Proof status"), <Status value={remote.data.proofStatus} />],
              [t("Issued"), date(remote.data.issuedAt)],
              [t("Expires"), remote.data.expiresAt ? date(remote.data.expiresAt) : t("No expiry")],
              [t("Revoked at"), date(remote.data.revokedAt)],
              [t("Anchored at"), date(remote.data.anchoredAt)],
              [t("Network"), remote.data.chainId ?? "—"],
            ]}
          />
          {remote.data.credentialHash && (
            <Field label={t("Credential hash")}>
              <output style={{ overflowWrap: "anywhere" }}>{remote.data.credentialHash}</output>
            </Field>
          )}
          {remote.data.contractAddress && (
            <Field label={t("Registry address")}>
              <output style={{ overflowWrap: "anywhere" }}>{remote.data.contractAddress}</output>
            </Field>
          )}
          <Button variant="outline" onClick={remote.reload}>
            {t("Refresh verification")}
          </Button>
        </section>
      )}
    </>
  )
}
export default function VerifyPage() {
  const t = useT()
  const { certificateId = "" } = useParams()
  const [serial, setSerial] = useState(certificateId)
  const navigate = useNavigate()
  return (
    <>
      <PublicHeader />
      <main className="sporg">
        <h1>{t("Verify certificate")}</h1>
        <form
          className="sporg-card sporg-form"
          onSubmit={(e) => {
            e.preventDefault()
            navigate(`/verify/${encodeURIComponent(serial.trim())}`)
          }}
        >
          <Field label={t("Credential ID")}>
            <input
              required
              maxLength={80}
              value={serial}
              onChange={(e) => setSerial(e.target.value)}
            />
          </Field>
          <Button type="submit" disabled={!serial.trim()}>
            {t("Verify")}
          </Button>
        </form>
        {certificateId && <VerificationPanel key={certificateId} serial={certificateId} />}
      </main>
      <PublicFooter />
    </>
  )
}
