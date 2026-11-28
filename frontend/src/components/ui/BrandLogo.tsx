import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useTheme } from "@/contexts/theme"
import { primaryDark, primaryLight } from "@/assets/brand/index"
import { Link } from "react-router-dom"

export default function BrandLogo({
  to = "/",
  compact = false,
}: {
  to?: string
  compact?: boolean
}) {
  useUiLocale()

  const { resolvedTheme } = useTheme()
  return (
    <Link to={to} className="brand-logo" aria-label={tr("SkillProof home")}>
      <img
        src={resolvedTheme === "dark" ? primaryDark : primaryLight}
        alt={tr("SkillProof")}
        className={compact ? "brand-logo__image brand-logo__image--compact" : "brand-logo__image"}
      />
    </Link>
  )
}
