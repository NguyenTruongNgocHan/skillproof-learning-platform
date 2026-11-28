import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import CommunityContentCard from "@/features/learner/community/components/CommunityContentCard"
import type { CommunityContentItem } from "@/features/learner/community/data/communityContent"
import EmptyState from "@/components/feedback/EmptyState"
import { Search } from "lucide-react"

interface CommunityGridProps {
  items: CommunityContentItem[]
  isAuthenticated: boolean
  onProtectedAction: (item: CommunityContentItem) => void
}

export default function CommunityGrid({
  items,
  isAuthenticated,
  onProtectedAction,
}: CommunityGridProps) {
  useUiLocale()

  if (items.length === 0) {
    return (
      <EmptyState
        icon={Search}
        title={tr("No content found")}
        description={tr("Try adjusting your filters.")}
      />
    )
  }

  return (
    <div
      style={{
        display: "grid",
        gridTemplateColumns: "repeat(auto-fill, minmax(280px, 1fr))",
        gap: "16px",
      }}
    >
      {items.map((item) => (
        <CommunityContentCard
          key={item.id}
          item={item}
          isAuthenticated={isAuthenticated}
          onProtectedAction={onProtectedAction}
        />
      ))}
    </div>
  )
}
