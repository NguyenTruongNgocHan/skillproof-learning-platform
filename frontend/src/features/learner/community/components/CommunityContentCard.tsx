import type { ReactNode } from "react"
import { money } from "@/locales/index"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import type { CommunityContentItem } from "@/features/learner/community/data/communityContent"
import Button from "@/components/ui/Button"
function difficultyStyle(difficulty: CommunityContentItem["difficulty"]): {
  background: string
  color: string
} {
  switch (difficulty) {
    case "Beginner":
      return { background: "var(--success-bg)", color: "var(--success)" }
    case "Intermediate":
      return { background: "var(--warning-bg)", color: "var(--warning)" }
    case "Advanced":
      return { background: "var(--error-bg)", color: "var(--error)" }
  }
}
interface CommunityContentCardProps {
  item: CommunityContentItem
  actions?: ReactNode
  busy?: boolean
  isAuthenticated: boolean
  onProtectedAction: (item: CommunityContentItem) => void
}
export default function CommunityContentCard({
  item,
  actions,
  busy,
  onProtectedAction,
}: CommunityContentCardProps) {
  useUiLocale()

  const typeBadge =
    item.type === "Quiz"
      ? { background: "var(--info-bg)", color: "var(--info)" }
      : { background: "var(--brand-soft)", color: "var(--brand)" }
  const diffStyle = difficultyStyle(item.difficulty)
  return (
    <div
      style={{
        background: "var(--surface)",
        borderRadius: "12px",
        padding: "20px",
        border: "1px solid var(--border)",
        display: "flex",
        flexDirection: "column",
        gap: "12px",
      }}
    >
      {/* Top row: type + free/paid badges */}
      <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
        <span
          style={{
            ...typeBadge,
            fontSize: "0.75rem",
            fontWeight: 600,
            padding: "2px 10px",
            borderRadius: "999px",
          }}
        >
          {tr(item.type ?? "Practice")}
        </span>
        <span
          style={{
            fontSize: "0.75rem",
            fontWeight: 500,
            padding: "2px 10px",
            borderRadius: "999px",
            ...(item.free
              ? { background: "var(--success-bg)", color: "var(--success)" }
              : { background: "var(--bg-subtle)", color: "var(--fg-muted)" }),
          }}
        >
          {item.free ? tr("Free") : item.priceVnd !== undefined ? money(item.priceVnd) : tr("Paid")}
        </span>
      </div>

      {/* Title */}
      <p
        style={{
          fontWeight: 600,
          color: "var(--fg)",
          fontSize: "1rem",
          lineHeight: 1.4,
          margin: 0,
        }}
      >
        {item.title}
      </p>

      {item.creator && (
        <p className="text-sm text-muted-skin">
          {tr("by")} {item.creator}
        </p>
      )}
      {item.description && <p className="text-sm text-muted-skin">{item.description}</p>}
      {/* Topic + Difficulty */}
      <div
        style={{
          display: "flex",
          gap: "8px",
          flexWrap: "wrap",
          alignItems: "center",
        }}
      >
        <span
          style={{
            fontSize: "0.75rem",
            fontWeight: 500,
            padding: "2px 10px",
            borderRadius: "999px",
            background: "var(--bg-subtle)",
            color: "var(--fg-muted)",
          }}
        >
          {item.topic}
        </span>
        <span
          style={{
            fontSize: "0.75rem",
            fontWeight: 500,
            padding: "2px 10px",
            borderRadius: "999px",
            ...diffStyle,
          }}
        >
          {tr(item.difficulty)}
        </span>
      </div>

      {(item.questions !== undefined || item.rating !== undefined) && (
        <p className="text-sm text-muted-skin">
          {item.questions !== undefined && (
            <>
              {item.questions} {tr("Questions")}
            </>
          )}
          {item.rating !== undefined && (
            <>
              {" "}
              · ★ {item.rating} ({item.reviewCount ?? 0})
            </>
          )}
        </p>
      )}
      {/* CTA */}
      <div style={{ marginTop: "auto" }}>
        <Button
          disabled={busy}
          variant="primary"
          size="sm"
          style={{ width: "100%" }}
          onClick={() => onProtectedAction(item)}
        >
          {tr(item.free ? "Start practice" : "Purchase access")}
        </Button>
      </div>
      {actions}
    </div>
  )
}
