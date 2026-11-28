import { useState } from "react"
import { Link, useNavigate } from "react-router-dom"
import { Award, Search, ShieldCheck } from "lucide-react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import Button from "@/components/ui/Button"
import "../../../../learner/discovery/styles/learner-home.css"

export default function PublicCredentialsPage() {
  useUiLocale()
  const navigate = useNavigate()
  const [credentialId, setCredentialId] = useState("")
  return <><PublicHeader/><main className="sporg credentials-discovery">
    <header className="course-discovery__hero"><span>{tr("ON-CHAIN CREDENTIALS")}</span><h1>{tr("Verify a certificate")}</h1><p>{tr("Enter the credential ID to check the certificate record and its confirmed blockchain proof.")}</p></header>
    <div className="credentials-trust"><ShieldCheck size={18}/>{tr("Verification reads the current certificate and chain state. The backend does not expose a public certificate search/list API.")}</div>
    <form className="credentials-search" onSubmit={(event) => { event.preventDefault(); const id = credentialId.trim(); if (id) navigate(`/verify/${encodeURIComponent(id)}`) }}>
      <Award size={18}/><input required maxLength={200} value={credentialId} onChange={(event) => setCredentialId(event.target.value)} placeholder={tr("Credential ID")}/><Button type="submit" disabled={!credentialId.trim()}><Search size={16}/>{tr("Verify")}</Button>
    </form>
    <p className="credentials-trust">{tr("Need the original issuer or course? Verify the credential first; a catalog listing is separate from credential verification.")}</p>
    <Link to="/catalog">{tr("Explore courses")}</Link>
  </main><PublicFooter/></>
}
