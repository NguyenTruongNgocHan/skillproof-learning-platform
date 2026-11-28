import type { ReactNode } from "react"
import { ArrowLeft, CheckCircle2, GraduationCap } from "lucide-react"
import { Link } from "react-router-dom"
import { t as tr, useLocale } from "@/locales/index"
import LearnerAssistant from "@/features/learner/assistant/LearnerAssistant"
import "../styles/learning-player.css"

export default function LearningPlayerLayout({
  courseTitle,
  version,
  progress,
  children,
}: {
  courseTitle: string
  version: number
  progress: number
  children: ReactNode
}) {
  useLocale()
  return (
    <div className="learning-player">
      <header className="learning-player__topbar">
        <Link to="/app/learning" className="learning-player__back">
          <ArrowLeft size={17} /> <span>{tr("My learning")}</span>
        </Link>
        <div className="learning-player__course" title={courseTitle}>
          <GraduationCap size={19} />
          <strong>{courseTitle}</strong>
          <span>{tr("Version {version}", { version })}</span>
        </div>
        <div className="learning-player__top-progress" aria-label={tr("Course progress")}>
          <div>
            <span style={{ width: `${progress}%` }} />
          </div>
          <strong>{progress}%</strong>
          {progress === 100 && <CheckCircle2 size={17} aria-label={tr("Completed")} />}
        </div>
      </header>
      <main className="learning-player__main">{children}</main>
      <LearnerAssistant />
    </div>
  )
}
