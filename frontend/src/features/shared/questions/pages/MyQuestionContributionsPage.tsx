import { useCallback, useEffect, useState } from "react"
import { WorkspacePage, Field } from "@/components/workspace/WorkspacePage"
import { useAction, useRemote } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { useT } from "@/locales/index"
import { parseContributionOptions, questionContributionApi } from "../../quiz/api/questionContributionApi"
import "./question-contributions.css"

export default function MyQuestionContributionsPage() {
  const t = useT()
  const [open, setOpen] = useState(false)
  const [skillId, setSkillId] = useState("")
  const [difficulty, setDifficulty] = useState<
    "VERY_EASY" | "EASY" | "MEDIUM" | "HARD" | "VERY_HARD"
  >("EASY")
  const [visibility, setVisibility] = useState<"PRIVATE" | "PUBLIC">("PRIVATE")
  const [stem, setStem] = useState("")
  const [explanation, setExplanation] = useState("")
  const [options, setOptions] = useState([
    { body: "", correct: true },
    { body: "", correct: false },
  ])
  const action = useAction()
  const history = useRemote(useCallback(() => questionContributionApi.mine(), []))
  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape" && !action.busy) setOpen(false)
    }
    window.addEventListener("keydown", onKeyDown)
    return () => window.removeEventListener("keydown", onKeyDown)
  }, [open, action.busy])
  const updateOption = (index: number, body: string) =>
    setOptions((items) => items.map((item, i) => (i === index ? { ...item, body } : item)))
  return (
    <WorkspacePage
      title={t("My question contributions")}
      actions={<Button onClick={() => setOpen(true)}>{t("Contribute a question")}</Button>}
    >
      <p>{t("Submit questions to the shared pool and follow each review decision here.")}</p>
      <RemoteState {...history} retry={history.reload} />
      <div className="sp-question-contribution-list">
        {(history.data ?? []).map((item) => (
          <article className="sporg-card" key={item.id}>
            <div className="sporg-row sporg-row--between">
              <strong>{item.stem ?? item.proposed_stem}</strong>
              <span className={`sporg-pill sporg-pill--${item.status.toLowerCase()}`}>
                {t(item.status)}
              </span>
            </div>
            <p>
              {t(item.difficulty)} · {t(item.visibility)} ·{" "}
              {item.created_at ? new Date(item.created_at).toLocaleString() : ""}
            </p>
            {item.reason && (
              <p>
                {t("Review note")}: {item.reason}
              </p>
            )}
            <ol>
              {parseContributionOptions(item.options_json ?? item.proposed_options).map(
                (option, index) => (
                  <li key={`${item.id}-${index}`}>
                    {option.body}
                    {option.correct ? ` · ${t("Correct answer")}` : ""}
                  </li>
                ),
              )}
            </ol>
          </article>
        ))}
      </div>
      <ActionNotice {...action} />
      {open && (
        <div
          className="sp-modal-backdrop"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !action.busy) setOpen(false)
          }}
        >
          <section
            className="sp-modal sp-question-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="question-modal-title"
          >
            <header className="sp-question-modal__header">
              <div>
                <span>{t("Learning activity")}</span>
                <h2 id="question-modal-title">{t("Contribute a question")}</h2>
                <p>{t("The shared question bank is reviewed by administrators.")}</p>
              </div>
              <Button
                variant="ghost"
                type="button"
                disabled={action.busy}
                aria-label={t("Close")}
                onClick={() => setOpen(false)}
              >
                ×
              </Button>
            </header>
            <form
              className="sporg-card sporg-form"
              onSubmit={(event) => {
                event.preventDefault()
                void action.run(async () => {
                  await questionContributionApi.submit({
                    skillId,
                    difficulty,
                    stem: stem.trim(),
                    options: options.map((option) => ({ ...option, body: option.body.trim() })),
                    explanation: explanation.trim(),
                    visibility,
                  })
                  await history.reload()
                  setOpen(false)
                  setStem("")
                  setExplanation("")
                  setSkillId("")
                  setVisibility("PRIVATE")
                  setOptions([
                    { body: "", correct: true },
                    { body: "", correct: false },
                  ])
                }, t("Question submitted for review."))
              }}
            >
              <Field label={t("Skill ID (UUID)")}>
                <Input
                  value={skillId}
                  required
                  maxLength={36}
                  placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
                  onChange={(event) => setSkillId(event.target.value.trim())}
                />
              </Field>
              <Field label={t("Difficulty")}>
                <select
                  value={difficulty}
                  onChange={(event) => setDifficulty(event.target.value as typeof difficulty)}
                >
                  {["VERY_EASY", "EASY", "MEDIUM", "HARD", "VERY_HARD"].map((value) => (
                    <option key={value} value={value}>
                      {t(value)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label={t("Question visibility")}>
                <select
                  value={visibility}
                  onChange={(event) => setVisibility(event.target.value as "PRIVATE" | "PUBLIC")}
                >
                  <option value="PRIVATE">{t("Private to me and approved source")}</option>
                  <option value="PUBLIC">{t("Request public question-bank review")}</option>
                </select>
              </Field>
              {visibility === "PUBLIC" && (
                <p role="note">
                  {t(
                    "Public contributions are checked for possible duplicates and require administrator approval. Existing questions are never overwritten or deleted.",
                  )}
                </p>
              )}
              <Input
                label={t("Question")}
                value={stem}
                maxLength={2000}
                required
                onChange={(event) => setStem(event.target.value)}
              />
              <fieldset className="sporg-form">
                <legend>{t("Answer options")}</legend>
                {options.map((option, index) => (
                  <div className="sporg-row" key={index}>
                    <Input
                      label={t("Option {number}", { number: index + 1 })}
                      value={option.body}
                      maxLength={1000}
                      required
                      onChange={(event) => updateOption(index, event.target.value)}
                    />
                    <label className="sporg-checkbox">
                      <input
                        type="radio"
                        name="correct-option"
                        checked={option.correct}
                        onChange={() =>
                          setOptions((items) =>
                            items.map((item, i) => ({ ...item, correct: i === index })),
                          )
                        }
                      />
                      {t("Correct answer")}
                    </label>
                    {options.length > 2 && (
                      <Button
                        type="button"
                        variant="outline"
                        onClick={() => setOptions((items) => items.filter((_, i) => i !== index))}
                      >
                        {t("Remove")}
                      </Button>
                    )}
                  </div>
                ))}
                {options.length < 8 && (
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => setOptions((items) => [...items, { body: "", correct: false }])}
                  >
                    {t("Add option")}
                  </Button>
                )}
              </fieldset>
              <Field label={t("Explanation")}>
                <textarea
                  maxLength={4000}
                  value={explanation}
                  onChange={(event) => setExplanation(event.target.value)}
                />
              </Field>
              <Button
                type="submit"
                disabled={
                  action.busy || !skillId || options.filter((item) => item.correct).length !== 1
                }
              >
                {t("Submit for review")}
              </Button>
              <ActionNotice {...action} />
            </form>
          </section>
        </div>
      )}
    </WorkspacePage>
  )
}
