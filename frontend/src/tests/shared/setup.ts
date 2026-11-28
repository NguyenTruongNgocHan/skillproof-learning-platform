import "@testing-library/jest-dom/vitest"

import { beforeEach } from "vitest"
import { setLocale } from "@/locales/index"
beforeEach(() => setLocale("en"))

if (!window.matchMedia)
  Object.defineProperty(window, "matchMedia", {
    writable: true,
    value: (query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addListener: () => {},
      removeListener: () => {},
      addEventListener: () => {},
      removeEventListener: () => {},
      dispatchEvent: () => true,
    }),
  })
