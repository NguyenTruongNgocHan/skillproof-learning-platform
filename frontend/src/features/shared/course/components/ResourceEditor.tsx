import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useState } from "react"
import { useAction } from "@/hooks/useRemote"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { ActionNotice } from "@/components/ui/RemoteState"
import { courseApi } from "../api/courseApi"
import type { CourseResource, ResourceInput, ResourceKind } from "../types/course.types"
export function ResourceEditor({
  lessonId,
  position,
  value,
  close,
  refresh,
}: {
  lessonId: string
  position: number
  value?: CourseResource
  close: () => void
  refresh: () => void
}) {
  useUiLocale()

  const action = useAction(refresh)
  const [form, setForm] = useState<ResourceInput>({
    position,
    kind: value?.kind ?? "ARTICLE",
    title: value?.title ?? "",
    body: value?.body ?? "",
    url: value?.url ?? "",
    required: value?.required ?? true,
    preview: value?.preview ?? false,
  })
  return (
    <WorkspaceDialog
      title={value ? tr("Edit resource") : tr("Add resource")}
      busy={action.busy}
      close={() => {
        if (window.confirm(tr("Discard resource changes?"))) close()
      }}
    >
      <p>
        {tr(
          "Changing the resource type removes its existing draft attachments when saved. Upload matching files for the new type.",
        )}
      </p>
      <form
        className="sporg-form"
        onSubmit={(e) => {
          e.preventDefault()
          void action.run(async () => {
            const input = {
              ...form,
              body: form.body || null,
              url: form.url || null,
            }
            if (value) await courseApi.editResource(value.id, input)
            else await courseApi.resource(lessonId, input)
            close()
          })
        }}
      >
        <Input
          label={tr("Title")}
          required
          maxLength={180}
          value={form.title}
          onChange={(e) => setForm({ ...form, title: e.target.value })}
        />
        <div className="sporg-fields">
          <label>
            {tr("Type")}
            <select
              value={form.kind}
              onChange={(e) =>
                setForm({
                  ...form,
                  kind: e.target.value as ResourceKind,
                  body: "",
                  url: "",
                })
              }
            >
              {["ARTICLE", "LINK", "VIDEO", "FILE", "AUDIO", "IMAGE"].map((k) => (
                <option key={k}>{k}</option>
              ))}
            </select>
          </label>
          <Input
            label={tr("Position")}
            type="number"
            required
            min={1}
            value={form.position}
            onChange={(e) => setForm({ ...form, position: Number(e.target.value) })}
          />
        </div>
        {form.kind === "ARTICLE" && (
          <label>
            {tr("Article")}
            <textarea
              required
              maxLength={100000}
              value={form.body ?? ""}
              onChange={(e) => setForm({ ...form, body: e.target.value })}
            />
          </label>
        )}
        {["LINK", "VIDEO"].includes(form.kind) && (
          <Input
            label={
              form.kind === "VIDEO"
                ? tr("HTTPS video URL (optional; upload a video after saving)")
                : tr("HTTPS URL")
            }
            type="url"
            required={form.kind === "LINK"}
            maxLength={1000}
            value={form.url ?? ""}
            onChange={(e) => setForm({ ...form, url: e.target.value })}
          />
        )}
        {!value ? (
          <>
            <label className="sporg-checkbox">
              <input
                type="checkbox"
                checked={form.required}
                onChange={(e) => setForm({ ...form, required: e.target.checked })}
              />{" "}
              {tr("Required for completion")}
            </label>
            <label className="sporg-checkbox">
              <input
                type="checkbox"
                checked={form.preview}
                onChange={(e) => setForm({ ...form, preview: e.target.checked })}
              />{" "}
              {tr("Allow preview")}
            </label>
          </>
        ) : (
          <p>
            {tr(
              "Required and preview flags are read-only: the current resource update API does not modify them.",
            )}
          </p>
        )}
        {["FILE", "AUDIO", "IMAGE"].includes(form.kind) && (
          <p>
            {tr(
              "Save this resource, then open Files to upload the actual attachment before publishing.",
            )}
          </p>
        )}
        <ActionNotice {...action} />
        <Button disabled={action.busy} type="submit">
          {action.busy ? tr("Saving…") : tr("Save resource")}
        </Button>
      </form>
    </WorkspaceDialog>
  )
}
