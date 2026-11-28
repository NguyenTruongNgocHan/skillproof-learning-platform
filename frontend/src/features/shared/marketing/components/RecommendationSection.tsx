import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import Container from "@/components/ui/Container"
import SectionHeading from "@/components/ui/SectionHeading"
import { ArrowRight, Compass, Layers3, Sparkles } from "lucide-react"
export default function RecommendationSection() {
  useUiLocale()
  return (
    <section className="marketing-section bg-subtle-skin">
      <Container>
        <SectionHeading
          eyebrow={tr("A SMARTER NEXT STEP")}
          title={tr("Find a more relevant next step.")}
          subtitle={tr(
            "Sign in to ask for course suggestions. SkillProof combines your chosen goals, course skills and available learning signals to build a ranked Learning Path.",
          )}
        />
        <div className="recommendation-steps">
          <div>
            <Compass size={25} />
            <span>{tr("01 Define a goal")}</span>
            <p>{tr("Tell SkillProof what you want to learn.")}</p>
          </div>
          <ArrowRight className="recommendation-arrow" size={22} />
          <div>
            <Layers3 size={25} />
            <span>{tr("02 Discover content")}</span>
            <p>{tr("Rank eligible paths and practice content for your skills.")}</p>
          </div>
          <ArrowRight className="recommendation-arrow" size={22} />
          <div>
            <Sparkles size={25} />
            <span>{tr("03 Refine suggestions")}</span>
            <p>{tr("Use relevant activity and feedback when available.")}</p>
          </div>
        </div>
        <p className="recommendation-disclosure">
          {tr(
            "Recommendations are suggestions only; enrollment, course progress and certificate eligibility follow the published course rules.",
          )}
        </p>
      </Container>
    </section>
  )
}
