import type { ReactNode } from "react"
import LearnerExploreHeader from "./LearnerExploreHeader"
import LearnerAssistant from "@/features/learner/assistant/LearnerAssistant"
import "../styles/learner-explore.css"

export default function LearnerExploreLayout({ children }: { children: ReactNode }) {
  return (
    <div className="learner-explore-layout">
      <LearnerExploreHeader />
      <main className="learner-explore-layout__main">{children}</main>
      <LearnerAssistant />
    </div>
  )
}
