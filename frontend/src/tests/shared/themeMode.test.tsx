import { act, cleanup, fireEvent, render, screen } from "@testing-library/react"
import { afterEach, describe, it, expect } from "vitest"
import { ThemeProvider, useTheme } from "@/contexts/theme"
function Probe() {
  const { setTheme, resolvedTheme } = useTheme()
  return (
    <>
      <output>{resolvedTheme}</output>
      <button onClick={() => setTheme("dark")}>Dark mode</button>
      <button onClick={() => setTheme("light")}>Light mode</button>
    </>
  )
}
afterEach(() => {
  cleanup()
  localStorage.removeItem("skillproof-theme")
})
describe("shared theme preference", () => {
  it("applies both themes to the root and persists the preference", () => {
    render(
      <ThemeProvider>
        <Probe />
      </ThemeProvider>,
    )
    fireEvent.click(screen.getByText("Dark mode"))
    expect(document.documentElement.dataset.theme).toBe("dark")
    expect(document.documentElement.style.colorScheme).toBe("dark")
    expect(localStorage.getItem("skillproof-theme")).toBe("dark")
    fireEvent.click(screen.getByText("Light mode"))
    expect(document.documentElement.dataset.theme).toBe("light")
  })
  it("honors an existing dark preference before paint", () => {
    localStorage.setItem("skillproof-theme", "dark")
    render(
      <ThemeProvider>
        <Probe />
      </ThemeProvider>,
    )
    expect(document.documentElement.dataset.theme).toBe("dark")
  })
  it("updates another tab without requiring a reload", () => {
    localStorage.setItem("skillproof-theme", "light")
    render(
      <ThemeProvider>
        <Probe />
      </ThemeProvider>,
    )
    act(() =>
      window.dispatchEvent(
        new StorageEvent("storage", { key: "skillproof-theme", newValue: "dark" }),
      ),
    )
    expect(document.documentElement.dataset.theme).toBe("dark")
  })
})
