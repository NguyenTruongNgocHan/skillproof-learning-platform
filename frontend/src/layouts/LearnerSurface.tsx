import type { ReactNode } from "react"

import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import LearnerExploreLayout from "@/features/learner/discovery/components/LearnerExploreLayout"
import PublicFooter from "@/layouts/PublicFooter"
import PublicHeader from "@/layouts/PublicHeader"

interface LearnerSurfaceProps {
  children: ReactNode
  publicClassName?: string
}

export default function LearnerSurface({
  children,
  publicClassName = "public-page",
}: LearnerSurfaceProps) {
  const { user } = useAuth()

  if (user?.role === "LEARNER") return <LearnerExploreLayout>{children}</LearnerExploreLayout>

  return (
    <div className={publicClassName}>
      <PublicHeader />
      {children}
      <PublicFooter />
    </div>
  )
}
