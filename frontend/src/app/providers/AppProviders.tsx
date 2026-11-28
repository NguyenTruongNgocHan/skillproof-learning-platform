import { ThemeProvider } from "@/contexts/theme"
import { AuthProvider } from "@/features/shared/auth/providers/AuthProvider"
import { OrganizationProvider } from "@/features/shared/organization/providers/OrganizationProvider"
import { ToastProvider } from "@/contexts/toast"
import { ReactNode } from "react"

export function AppProviders({ children }: { children: ReactNode }) {
  return (
    <ThemeProvider>
      <AuthProvider>
        <OrganizationProvider>
          <ToastProvider>{children}</ToastProvider>
        </OrganizationProvider>
      </AuthProvider>
    </ThemeProvider>
  )
}
