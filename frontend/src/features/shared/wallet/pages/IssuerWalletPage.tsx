import { useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useState } from "react"
import { Link } from "react-router-dom"
import { walletApi, connectWallet, signOwnership } from "../api/walletApi"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Status, Ref, Empty } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import { useT } from "@/locales/index"

export default function IssuerWalletPage({ admin = false }: { admin?: boolean }) {
  useUiLocale()
  const t = useT()
  const { organization, isOwner, can } = useOrganizationContext()
  const orgId = organization?.id ?? ""
  const queue = useRemote(useCallback(() => admin ? walletApi.adminChainQueue() : Promise.resolve([]), [admin]))
  const [applicationId, setApplicationId] = useState("")
  const [mediaAssetId, setMediaAssetId] = useState("")
  const [evidenceType, setEvidenceType] = useState("BUSINESS_REGISTRATION")
  const [walletMessage, setWalletMessage] = useState("")
  const action = useAction(queue.reload)

  if (admin) return (
    <WorkspacePage title={t("Certificate chain operations")}>
      <p>{t("This queue is the admin reconciliation view. Organizers sign operations from an operation ID through their course-scoped issue permission.")}</p>
      <RemoteState {...queue} retry={queue.reload} />
      <ActionNotice {...action} />
      {!queue.data?.length && <Empty title={t("No certificate chain operations")} />}
      <div className="freeze-table-wrap"><table className="freeze-table"><thead><tr><th>{t("Operation")}</th><th>{t("Certificate")}</th><th>{t("Type")}</th><th>{t("Status")}</th><th>{t("Transaction")}</th><th /></tr></thead><tbody>
        {queue.data?.map((row) => {
          const id = String(row.id ?? row.operation_id ?? "")
          const status = String(row.status ?? "")
          return <tr key={id}><td><Ref value={id} /></td><td><Ref value={String(row.certificate_id ?? "")} /></td><td>{String(row.operation_type ?? "")}</td><td><Status value={status} /></td><td>{row.transaction_hash ? <Ref value={String(row.transaction_hash)} /> : "—"}</td><td className="sporg-actions">
            {status === "SUBMITTED" && <Button variant="outline" disabled={action.busy} onClick={() => void action.run(() => walletApi.confirmChainOperation(id), t("Chain operation confirmed."))}>{t("Verify receipt")}</Button>}
            {status === "SUBMITTED" && <Button variant="outline" disabled={action.busy} onClick={() => void action.run(() => walletApi.retryRevertedOperation(id), t("Reverted operation marked retryable."))}>{t("Check reverted")}</Button>}
          </td></tr>
        })}
      </tbody></table></div>
    </WorkspacePage>
  )

  const allowed = Boolean(orgId && (isOwner || can("ISSUE_CERTIFICATES", "ORGANIZATION", orgId)))
  return (
    <WorkspacePage title={t("Issuer application and wallet")}>
      <p>{t("Only an approved organization can apply to issue certificates. Admin decisions are handled in the issuer review queue.")}</p>
      <p role="note">{t("The backend has no endpoint to read the organization's existing issuer application or wallet status. Keep this page open while completing the current application; a read API is needed to resume after reload.")}</p>
      {!allowed && <p role="alert">{t("You need the organization certificate-issuance permission to manage this application.")}</p>}
      {!applicationId && <Button disabled={!allowed || action.busy} onClick={() => void action.run(async () => {
        const result = await walletApi.createApplication(orgId)
        setApplicationId(result.applicationId)
      }, t("Issuer application created."))}>{t("Start issuer application")}</Button>}
      {applicationId && <section className="sporg-card">
        <h2>{t("Issuer application")}</h2>
        <p><Ref value={applicationId} /></p>
        <MediaPanel scope="ISSUER" writable={allowed} onUploaded={(item) => setMediaAssetId(item.id)} />
        <div className="sporg-fields">
          <label>{t("Evidence type")}<select value={evidenceType} onChange={(event) => setEvidenceType(event.target.value)}>{["BUSINESS_REGISTRATION", "TAX_DOCUMENT", "OTHER"].map((value) => <option key={value}>{value}</option>)}</select></label>
          <label>{t("Uploaded media asset ID")}<input value={mediaAssetId} readOnly placeholder={t("Upload a document first")} /></label>
        </div>
        <div className="sporg-actions">
          <Button variant="outline" disabled={!allowed || !mediaAssetId || action.busy} onClick={() => void action.run(async () => {
            await walletApi.addEvidence(applicationId, mediaAssetId, evidenceType)
            setMediaAssetId("")
          }, t("Evidence attached."))}>{t("Attach evidence")}</Button>
          <Button disabled={!allowed || action.busy} onClick={() => void action.run(() => walletApi.submitApplication(applicationId), t("Issuer application submitted for review."))}>{t("Submit for admin review")}</Button>
        </div>
      </section>}
      {applicationId && <section className="sporg-card">
        <h2>{t("Verify organization wallet")}</h2>
        <p>{t("Wallet binding is verified by signing a short-lived backend challenge; the private key stays in the wallet.")}</p>
        {walletMessage && <p role="status">{walletMessage}</p>}
        <Button disabled={!allowed || action.busy} onClick={() => void action.run(async () => {
          const address = await connectWallet()
          const chainId = await window.ethereum!.request({ method: "eth_chainId" })
          if (typeof chainId !== "string") throw new Error(t("Could not read wallet chain."))
          const decimalChainId = BigInt(chainId).toString(10)
          const challenge = await walletApi.walletChallenge(applicationId, address, decimalChainId)
          const signature = await signOwnership(challenge.challenge, address)
          await walletApi.verifyWallet(challenge.walletId, challenge.challenge, signature)
          setWalletMessage(t("Wallet ownership verified."))
        }, t("Wallet verified."))}>{t("Connect and verify wallet")}</Button>
      </section>}
      {orgId && <p><Link to="/organizer/certifications">{t("Manage certification programs")}</Link></p>}
      <ActionNotice {...action} />
    </WorkspacePage>
  )
}
