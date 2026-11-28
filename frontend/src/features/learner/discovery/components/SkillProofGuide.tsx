import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useNavigate } from "react-router-dom"
import { useSessionOnce } from "@/features/learner/discovery/hooks/useDiscoveryMotion"
import { learningGoalsApi } from "@/features/learner/my-space/learningGoalsApi"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import mascot from "@/imports/logo_dark.png"
import { ArrowUp, LockKeyhole, Sparkles, X } from "lucide-react"
import { useEffect, useState } from "react"

interface SkillProofGuideProps {
  open?: boolean
  onOpenChange?: (open: boolean) => void
  initialGoal?: string
}

export default function SkillProofGuide({
  open: controlledOpen,
  onOpenChange,
  initialGoal,
}: SkillProofGuideProps) {
  useUiLocale()
  const navigate = useNavigate()
  const [goal, setGoal] = useState(initialGoal ?? "")
  const [goalNotice, setGoalNotice] = useState("")
  const saveGoal = useAction()
  useEffect(() => {
    if (initialGoal) setGoal(initialGoal)
  }, [initialGoal])
  const [internalOpen, setInternalOpen] = useState(false)
  const [hintVisible, setHintVisible] = useState(false)
  const { seen, markSeen } = useSessionOnce("guide-hint")
  const open = controlledOpen ?? internalOpen

  function setOpen(value: boolean) {
    onOpenChange?.(value)
    if (!onOpenChange) setInternalOpen(value)
    if (value) {
      setHintVisible(false)
      markSeen()
    }
  }

  useEffect(() => {
    if (seen || open) return
    const timer = window.setTimeout(() => setHintVisible(true), 4200)
    const hide = window.setTimeout(() => {
      setHintVisible(false)
      markSeen()
    }, 8500)
    return () => {
      window.clearTimeout(timer)
      window.clearTimeout(hide)
    }
  }, [seen, open, markSeen])

  return (
    <div className="skillproof-guide">
      {open && (
        <aside className="skillproof-guide__panel" aria-label={tr("Learning goals")}>
          <header className="skillproof-guide__header">
            <div className="skillproof-guide__identity">
              <div className="skillproof-guide__avatar">
                <img src={mascot} alt="" />
              </div>
              <div>
                <strong>{tr("Learning goals")}</strong>
                <span>{tr("Your learning preferences")}</span>
              </div>
            </div>
            <button
              type="button"
              className="skillproof-guide__close"
              onClick={() => setOpen(false)}
              aria-label={tr("Close learning goals")}
            >
              <X size={18} />
            </button>
          </header>

          <div className="skillproof-guide__body">
            <div className="skillproof-guide__welcome">
              <img src={mascot} alt="" />
              <div>
                <strong>{tr("What are you working toward?")}</strong>
                <p>
                  {tr(
                    "Your goals and interests belong to your personal space. You stay in control of them.",
                  )}
                </p>
              </div>
            </div>

            <div className="skillproof-guide__suggestions">
              <button type="button" onClick={() => navigate("/catalog")}>
                <Sparkles size={15} />
                {tr("Explore learning paths")}
              </button>
              <button type="button" onClick={() => navigate("/profile")}>
                {tr("Learning preferences")}
              </button>
            </div>
            <form
              className="skillproof-guide__composer"
              onSubmit={(e) => {
                e.preventDefault()
                if (!goal.trim()) return
                setGoalNotice("")
                void saveGoal.run(async () => {
                  await learningGoalsApi.create({
                    title: goal.trim(),
                    skillId: null,
                    currentProficiency: null,
                    targetProficiency: null,
                    targetDate: null,
                    weeklyGoalMinutes: null,
                    isPrimary: false,
                    status: "ACTIVE",
                  })
                  setGoal("")
                  setGoalNotice(tr("Goal saved to your personal learning goals."))
                }, tr("Learning goal saved."))
              }}
            >
              <input
                type="text"
                required
                maxLength={1000}
                aria-label={tr("Learning goal")}
                placeholder={tr("What is your career goal?")}
                value={goal}
                onChange={(e) => setGoal(e.target.value)}
              />
              <button
                type="submit"
                aria-label={tr("Save goal")}
                disabled={!goal.trim() || saveGoal.busy}
              >
                <ArrowUp size={17} />
              </button>
            </form>
            <ActionNotice {...saveGoal} />
            {goalNotice && <p className="learner-inline-success" role="status">{goalNotice} <button type="button" onClick={() => { setOpen(false); navigate("/app/goals") }}>{tr("Manage goals")}</button></p>}
            <div className="skillproof-guide__privacy">
              <LockKeyhole size={14} />
              <span>{tr("You decide what becomes part of your learning profile.")}</span>
            </div>
          </div>
        </aside>
      )}

      {hintVisible && !open && (
        <div className="skillproof-guide__hint">{tr("Have something specific in mind?")}</div>
      )}

      <button
        type="button"
        className="skillproof-guide__trigger"
        onClick={() => setOpen(!open)}
        aria-expanded={open}
      >
        <span className="skillproof-guide__trigger-mascot">
          <img src={mascot} alt="" />
        </span>
        <span>{tr("Learning goals")}</span>
      </button>
    </div>
  )
}
