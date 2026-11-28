import { t as tr } from "@/locales/index"
import { AuthContext } from "@/features/shared/auth/providers/AuthProvider"
import { useContext } from "react"

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error(tr("useAuth must be used within AuthProvider"))
  return ctx
}
