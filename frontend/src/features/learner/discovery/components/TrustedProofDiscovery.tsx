import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import InteractiveCard from "@/features/learner/discovery/components/InteractiveCard"
import { ArrowRight, BadgeCheck, Fingerprint, ShieldCheck, Sparkles } from "lucide-react"
import { Link } from "react-router-dom"

export default function TrustedProofDiscovery() {
  useUiLocale()
  return (
    <InteractiveCard className="proof-experience">
      <div className="proof-experience__copy">
        <span className="proof-experience__eyebrow">
          <ShieldCheck size={15} />
          {tr("TRUSTED PROOF")}
        </span>
        <h3>{tr("Learning is only half the story.")}</h3>
        <p>
          {tr(
            "Understand the completion and assessment requirements behind achievements before working toward evidence you can share.",
          )}
        </p>
        <Link to="/app/eligibility">
          {tr("Explore eligibility")}
          <ArrowRight size={16} />
        </Link>
      </div>
      <div className="proof-experience__stage" aria-hidden="true">
        <div className="proof-experience__credential">
          <div className="proof-experience__credential-top">
            <span className="proof-experience__seal">
              <BadgeCheck size={24} />
            </span>
            <Fingerprint size={24} />
          </div>
          <span className="proof-experience__kicker">{tr("SKILLPROOF · VERIFIED")}</span>
          <strong>{tr("Verified achievement")}</strong>
          <span className="proof-experience__flow">
            {tr("Learning")}
            <i />
            {tr("Assessment")}
            <i />
            {tr("Proof")}
          </span>
          <div className="proof-experience__credential-foot">
            <span>{tr("Evidence-backed")}</span>
            <Sparkles size={17} />
          </div>
        </div>
      </div>
    </InteractiveCard>
  )
}
