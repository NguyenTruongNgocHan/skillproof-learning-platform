import type { ReactNode } from "react"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import AppShell from "./AppShell"
import PublicHeader from "./PublicHeader"
import LearnerExploreLayout from "@/features/learner/discovery/components/LearnerExploreLayout"
export default function LearnerShell({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  if (user?.role === "LEARNER" || user?.role === "ORGANIZER") return <LearnerExploreLayout>{children}</LearnerExploreLayout>
  if (user) return <AppShell><div className="learner-shell__content">{children}</div></AppShell>
  return <><PublicHeader />{children}</>
}
