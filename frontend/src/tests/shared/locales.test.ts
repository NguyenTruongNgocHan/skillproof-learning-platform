import { describe, it, expect } from "vitest"
import en from "@/locales/en/legacy.json"
import vi from "@/locales/vi/legacy.json"
import enc from "@/locales/en/common.json"
import vic from "@/locales/vi/common.json"
import { t, setLocale, getLocale } from "@/locales/index"
describe("localized application", () => {
  it("has matching catalogs and preserves interpolation parameters", () => {
    expect(Object.keys(vi).sort()).toEqual(Object.keys(en).sort())
    expect(Object.keys(vic).sort()).toEqual(Object.keys(enc).sort())
    const entries = { ...en, ...enc },
      translated: Record<string, string> = { ...vi, ...vic }
    for (const [key, value] of Object.entries(entries)) {
      expect((translated[key].match(/\{\w+\}/g) ?? []).sort(), key).toEqual(
        (value.match(/\{\w+\}/g) ?? []).sort(),
      )
    }
  })
  it("persists locale and formats translated parameters", () => {
    setLocale("vi")
    expect(getLocale()).toBe("vi")
    expect(localStorage.getItem("skillproof.locale")).toBe("vi")
    expect(document.documentElement.lang).toBe("vi")
    expect(t("Correct option {number}", { number: 2 })).toContain("2")
    expect(t("Question banks")).toBe("Ngân hàng câu hỏi")
  })
})
