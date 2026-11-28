import { createContext, useContext } from "react"

/** Marks pages that are already rendered inside the role workspace shell. */
export const AppShellContext = createContext<string | null>(null)
export const useAppShellPageTitle = () => useContext(AppShellContext)
