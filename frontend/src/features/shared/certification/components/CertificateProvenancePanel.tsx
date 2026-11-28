import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback } from "react"
import { apiClient } from "@/api/client/apiClient"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"

type Verification = {
  organizationName?: string
  credentialHash?: string
  proofStatus: string
  verificationStatus?: string
  contractAddress?: string
  tokenId?: string | number
  anchoredAt?: string
}

export function CertificateProvenancePanel({ serial }: { serial: string }) {
  useUiLocale()
  const remote = useRemote(useCallback(
    () => apiClient.get<Verification>(`/public/certificates/${encodeURIComponent(serial)}`),
    [serial],
  ))
  return <section className="sporg-card">
    <h3>{tr("Issuer provenance")}</h3>
    <RemoteState {...remote} retry={remote.reload} />
    {remote.data && <dl>
      <dt>{tr("Issuer organization")}</dt><dd>{remote.data.organizationName ?? "—"}</dd>
      <dt>{tr("Verification status")}</dt><dd>{remote.data.verificationStatus ?? "—"}</dd>
      <dt>{tr("Proof status")}</dt><dd>{remote.data.proofStatus}</dd>
      {remote.data.credentialHash && <><dt>{tr("Credential SHA-256")}</dt><dd><code style={{ overflowWrap: "anywhere" }}>{remote.data.credentialHash}</code></dd></>}
      {remote.data.contractAddress && <><dt>{tr("Contract")}</dt><dd><code>{remote.data.contractAddress}</code></dd></>}
      {remote.data.tokenId && <><dt>{tr("Token ID")}</dt><dd><code>{remote.data.tokenId}</code></dd></>}
      {remote.data.anchoredAt && <><dt>{tr("Anchored at")}</dt><dd>{new Date(remote.data.anchoredAt).toLocaleString()}</dd></>}
    </dl>}
  </section>
}
