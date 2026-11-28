import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import mascot from "@/imports/logo_dark.png"
import { ArrowRight, Search, Sparkles } from "lucide-react"

interface DiscoveryHeroProps {
  firstName: string
  onExplore: () => void
  onGuideOpen: () => void
}
const suggestions = ["Japanese", "Backend", "Communication"]

export default function DiscoveryHero({ firstName, onExplore, onGuideOpen }: DiscoveryHeroProps) {
  useUiLocale()
  return (
    <section className="discovery-hero">
      <div className="discovery-hero__ambient discovery-hero__ambient--one" />
      <div className="discovery-hero__ambient discovery-hero__ambient--two" />
      <div className="discovery-hero__inner">
        <div className="discovery-hero__copy">
          <span className="discovery-hero__welcome">
            {tr("Welcome back,")}
            {firstName}
          </span>
          <h1>
            {tr("What would you like")}
            <br />
            {tr("to")}
            <span>{tr("discover?")}</span>
          </h1>
          <p>
            {tr(
              "Learn something new, work toward a goal, or simply follow what catches your interest.",
            )}
          </p>
          <button type="button" className="discovery-search" onClick={onExplore}>
            <Search size={20} />
            <span>{tr("Search skills, topics, and learning paths...")}</span>
            <strong>
              {tr("Explore")}
              <ArrowRight size={16} />
            </strong>
          </button>
          <div className="discovery-hero__suggestions" aria-label={tr("Popular discovery ideas")}>
            <span>{tr("Try")}</span>
            {suggestions.map((item) => (
              <button key={item} type="button" onClick={onExplore}>
                {item}
              </button>
            ))}
            <button type="button" className="discovery-hero__surprise" onClick={onGuideOpen}>
              <Sparkles size={13} />
              {tr("Surprise me")}
            </button>
          </div>
        </div>
        <button
          type="button"
          className="discovery-hero__mascot"
          onClick={onGuideOpen}
          aria-label={tr("Open SkillProof Guide")}
        >
          <span className="discovery-hero__orbit" />
          <span className="discovery-hero__spark discovery-hero__spark--one">
            <Sparkles size={18} />
          </span>
          <span className="discovery-hero__spark discovery-hero__spark--two">
            <Sparkles size={12} />
          </span>
          <img src={mascot} alt="" />
          <span className="discovery-hero__mascot-note">{tr("Need a little direction?")}</span>
        </button>
      </div>
    </section>
  )
}
