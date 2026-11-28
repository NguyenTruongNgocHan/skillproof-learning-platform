import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import InteractiveCard from "@/features/learner/discovery/components/InteractiveCard"
import { ArrowRight, BrainCircuit, Check, Clock3, Target } from "lucide-react"
import { Link } from "react-router-dom"

export default function PracticeDiscovery() {
  useUiLocale()
  return (
    <InteractiveCard className="practice-experience">
      <div className="practice-experience__copy">
        <span className="practice-experience__label">
          <BrainCircuit size={15} />
          {tr("QUICK CHALLENGE")}
        </span>
        <h3>{tr("Ready to put your knowledge to work?")}</h3>
        <p>
          {tr(
            "Practice with available quizzes and assessments, then use the result to decide what to strengthen next.",
          )}
        </p>
        <div className="practice-experience__meta">
          <span>
            <Target size={15} />
            {tr("Skill-focused")}
          </span>
          <span>
            <Clock3 size={15} />
            {tr("Short sessions")}
          </span>
        </div>
        <Link to="/practice">
          {tr("Explore practice")}
          <ArrowRight size={16} />
        </Link>
      </div>
      <div className="practice-experience__visual" aria-hidden="true">
        <span className="practice-experience__visual-kicker">{tr("KNOWLEDGE CHECK")}</span>
        <div className="practice-experience__rings">
          <span />
          <span />
          <span />
          <span />
          <span />
        </div>
        <strong>
          {tr("Small challenge.")}
          <br />
          {tr("Useful signal.")}
        </strong>
        <div className="practice-experience__checks">
          <span>
            <Check size={13} />
            {tr("Focused")}
          </span>
          <span>
            <Check size={13} />
            {tr("Actionable")}
          </span>
        </div>
      </div>
    </InteractiveCard>
  )
}
