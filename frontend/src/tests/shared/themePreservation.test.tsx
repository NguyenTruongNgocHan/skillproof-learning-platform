import { afterEach, describe, it, expect, vi } from "vitest"
import { cleanup, render, screen, waitFor } from "@testing-library/react"
import { MemoryRouter } from "react-router-dom"
import LandingPage from "@/features/shared/marketing/pages/LandingPage"
import { setLocale } from "@/locales/index"
vi.mock("@/layouts/PublicHeader", () => ({
  default: () => <header data-testid="original-header" />,
}))
vi.mock("@/layouts/PublicFooter", () => ({
  default: () => <footer data-testid="original-footer" />,
}))
vi.mock("@/features/learner/learning/api/learningApi", () => ({
  learningApi: { discover: () => Promise.resolve([]) },
}))
vi.mock("@/features/shared/auth/hooks/useAuth", () => ({
  useAuth: () => ({ user: null, isAuthenticated: false }),
}))
afterEach(cleanup)
describe("original landing structure", () => {
  it("keeps all original marketing sections and public chrome", async () => {
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    )
    expect(screen.getByTestId("original-header")).toBeInTheDocument()
    expect(screen.getByTestId("original-footer")).toBeInTheDocument()
    expect(container.querySelectorAll("main section").length).toBeGreaterThanOrEqual(11)
    expect(container.querySelector(".hero-product")).toBeInTheDocument()
    expect(container.querySelector(".sp-verification__sheet")).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText("Loading…")).not.toBeInTheDocument())
  })
  it("switches visible marketing text without replacing the original structure", async () => {
    setLocale("vi")
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    )
    expect(screen.getByText("Xây dựng kỹ năng thực tế.")).toBeInTheDocument()
    expect(container.querySelector(".hero-product")).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText("Loading…")).not.toBeInTheDocument())
  })
})
