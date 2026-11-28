import { useSyncExternalStore } from "react"
import enCommon from "./en/common.json"
import viCommon from "./vi/common.json"
import enLegacy from "./en/legacy.json"
import viLegacy from "./vi/legacy.json"
export type Locale = "vi" | "en"
const dictionaries: Record<Locale, Record<string, string>> = {
  en: { ...enLegacy, ...enCommon },
  vi: { ...viLegacy, ...viCommon },
}
const reverse = new Map(Object.entries(dictionaries.vi).map(([key, value]) => [value, key]))
const listeners = new Set<() => void>()
let locale: Locale = "vi"
try {
  const saved = localStorage.getItem("skillproof.locale")
  if (saved === "en" || saved === "vi") locale = saved
} catch {
  /* In-memory preference remains available. */
}
export function getLocale() {
  return locale
}
export function setLocale(value: Locale) {
  if (value === locale) return
  locale = value
  try {
    localStorage.setItem("skillproof.locale", value)
  } catch {
    /* Optional storage. */
  }
  document.documentElement.lang = value
  listeners.forEach((listener) => listener())
}
export function useLocale() {
  return useSyncExternalStore(
    (listener) => {
      listeners.add(listener)
      return () => {
        listeners.delete(listener)
      }
    },
    getLocale,
    () => "vi" as Locale,
  )
}
export function t(key: string, variables: Record<string, string | number> = {}) {
  const message = dictionaries[locale][key] ?? dictionaries.en[key] ?? key
  return message.replace(/\{(\w+)\}/g, (match, k: string) => String(variables[k] ?? match))
}
/** User-generated titles/names are never translated; this helper is only for known static labels. */
export function tx(label: string) {
  const original = reverse.get(label)
  return t(original ?? label)
}
export function useT() {
  useLocale()
  return t
}
export function date(value?: string | null) {
  if (!value) return "—"
  const d = new Date(value)
  return Number.isNaN(d.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale === "vi" ? "vi-VN" : "en-GB", {
        dateStyle: "medium",
        timeStyle: "short",
      }).format(d)
}
export function number(value: number) {
  return new Intl.NumberFormat(locale === "vi" ? "vi-VN" : "en-GB").format(value)
}
export function money(value: number) {
  return new Intl.NumberFormat(locale === "vi" ? "vi-VN" : "en-GB", {
    style: "currency",
    currency: "VND",
    maximumFractionDigits: 0,
  }).format(value)
}
if (typeof document !== "undefined") document.documentElement.lang = locale
if (typeof window !== "undefined")
  window.addEventListener("storage", (event) => {
    if (event.key === "skillproof.locale" && (event.newValue === "vi" || event.newValue === "en"))
      setLocale(event.newValue)
  })

export function hasMessage(value: string) {
  return Object.prototype.hasOwnProperty.call(dictionaries.en, value) || reverse.has(value)
}
