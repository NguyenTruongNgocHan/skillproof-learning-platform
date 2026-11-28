import Input from "@/components/ui/Input"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import type { OrganizationApplication } from "../types/organization.types"
import { applicationFields } from "../validation/organizationApplication"

export function OrganizationApplicationFields({
  form,
  fieldErrors,
  disabled,
  onChange,
}: {
  form: OrganizationApplication
  fieldErrors: Record<string, string>
  disabled: boolean
  onChange: (key: keyof OrganizationApplication, value: string) => void
}) {
  useUiLocale()
  return (
    <div className="sporg-fields">
      {applicationFields.map((field) => (
        <Input
          key={field.key}
          id={`organization-${field.key}`}
          label={tr(field.label)}
          required={field.required}
          type={field.type}
          maxLength={field.maxLength}
          error={localizeFieldError(fieldErrors[field.key], field.maxLength)}
          disabled={disabled}
          value={form[field.key] ?? ""}
          onChange={(event) => onChange(field.key, event.target.value)}
        />
      ))}
    </div>
  )
}

function localizeFieldError(message: string | undefined, maxLength: number) {
  if (!message) return undefined
  if (message.endsWith("is required.")) return tr("This field is required.")
  if (message.startsWith("Use at most ")) return tr("Use at most {count} characters.", { count: maxLength })
  if (message === "Use an http:// or https:// website address.") return tr(message)
  if (message === "Enter a valid contact email.") return tr(message)
  return tr(message)
}
