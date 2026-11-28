import type { ReactNode } from "react"
import { Navigate } from "react-router-dom"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import type { UserRole } from "@/features/shared/auth/types/auth.types"
export function FeatureRoleGuard({ roles, children }: { roles: UserRole[]; children: ReactNode }) {
  const { user } = useAuth()
  if (!user) return <Navigate to="/login" replace />
  if (!roles.includes(user.role))
    return (
      <Navigate
        to={user.role === "ADMIN" ? "/admin" : user.role === "ORGANIZER" ? "/organizer" : "/app"}
        replace
      />
    )
  return <>{children}</>
}
