import { WorkspacePage } from "@/components/workspace/WorkspacePage"
import { useT } from "@/locales/index"

/** Taxonomy rows are migration-managed; the current backend intentionally exposes no write API. */
export default function TaxonomyPage() {
  const t = useT()
  return <WorkspacePage title={t("Domains and skills")}>
    <section className="sporg-card">
      <h2>{t("Taxonomy is managed by the database baseline")}</h2>
      <p>{t("The current backend does not provide taxonomy read or write endpoints. This page does not submit changes or show fabricated rows. Manage the skill_domain and skill seed data through the database migration or seed process.")}</p>
    </section>
  </WorkspacePage>
}
