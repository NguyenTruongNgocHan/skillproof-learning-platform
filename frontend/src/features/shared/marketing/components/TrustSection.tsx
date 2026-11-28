import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import Container from "@/components/ui/Container"
import { Building2, GraduationCap, ScanLine } from "lucide-react"

const audiences = [
  { icon: GraduationCap, label: "Learn with a clear goal" },
  { icon: Building2, label: "Build organization programs" },
  { icon: ScanLine, label: "Verify credentials independently" },
]

export default function TrustSection() {
  useUiLocale()
  return (
    <section className="marketing-audiences" aria-label={tr("SkillProof audiences")}>
      <Container>
        <p className="eyebrow">{tr("ONE CONNECTED JOURNEY")}</p>

        <div className="marketing-audience-grid">
          {audiences.map(({ icon: Icon, label }) => (
            <div className="marketing-audience" key={tr(label)}>
              <span className="marketing-audience-icon">
                <Icon size={22} aria-hidden="true" />
              </span>
              <span>{tr(label)}</span>
            </div>
          ))}
        </div>
      </Container>
    </section>
  )
}
