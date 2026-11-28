import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { setLocale, useLocale, t } from "@/locales/index"
export default function LanguageSwitcher() {
  useUiLocale()
  const locale = useLocale()
  return (
    <select
      className="sp-language"
      aria-label={t("Language")}
      value={locale}
      onChange={(e) => setLocale(e.target.value as "vi" | "en")}
    >
      <option value="vi">{tr("Tiếng Việt")}</option>
      <option value="en">{tr("English")}</option>
    </select>
  )
}
