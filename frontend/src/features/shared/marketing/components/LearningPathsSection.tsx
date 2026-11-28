import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback } from "react"
import { learningApi } from "@/features/learner/learning/api/learningApi"
import type { Path } from "@/features/learner/learning/types/learning.types"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import Container from "@/components/ui/Container"
import SectionHeading from "@/components/ui/SectionHeading"
import { Link } from "react-router-dom"

function PathCard({ path }: { path: Path }) {
  return (
    <Link
      to={`/catalog/${path.id}`}
      className="bg-skin rounded-xl border border-skin p-6 flex flex-col gap-4 hover:border-[var(--brand)] transition-colors"
    >
      <div>
        <h3 className="font-semibold text-lg text-skin mb-1">{path.title}</h3>
        <p className="text-xs text-muted-skin">{path.organization_name}</p>
      </div>
      <p className="text-sm text-muted-skin">{path.summary}</p>
      <span className="text-sm text-brand">{tr("View course")}</span>
    </Link>
  )
}
export default function LearningPathsSection() {
  useUiLocale()
  const paths = useRemote(useCallback(() => learningApi.discover(), []))
  return (
    <section className="py-24 bg-skin">
      <Container>
        <SectionHeading
          title={tr("Structured learning that leads somewhere.")}
          subtitle={tr(
            "Browse published courses with versioned lessons, resources, assessments and certification requirements.",
          )}
        />

        <RemoteState {...paths} retry={paths.reload} />
        <div className="grid md:grid-cols-3 gap-6 mb-10">
          {paths.data?.slice(0, 3).map((path) => (
            <PathCard key={path.id} path={path} />
          ))}
        </div>

        <div className="text-center">
          <Link
            to="/catalog"
            className="text-sm font-medium hover:underline"
            style={{ color: "var(--brand)" }}
          >
            {tr("Explore all courses →")}
          </Link>
        </div>
      </Container>
    </section>
  )
}
