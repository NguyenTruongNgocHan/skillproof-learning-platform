import type { AuthRepository } from "@/features/shared/auth/repositories/AuthRepository"
import type { AuthResult, LearnerPreferences, LoginCredentials, RegisterLearnerData, User } from "@/features/shared/auth/types/auth.types"
import { apiClient, refreshAccessToken, setAccessToken, type SessionResponse } from "@/api/client/apiClient"
import { sessionStore } from "@/storage/sessionStore"

type AuthPayload = SessionResponse & { tokenType?: string }
function userFrom(payload: AuthPayload, fallback?: { email?: string; displayName?: string }): User {
  const source = payload.user
  const id = source?.id ?? payload.userId ?? ""
  const email = source?.email ?? fallback?.email ?? sessionStore.email() ?? ""
  const status = source?.status ?? payload.status ?? "PENDING_VERIFICATION"
  const role = source?.role ?? payload.role ?? "LEARNER"
  return { id, email, fullName: source?.displayName ?? fallback?.displayName ?? email.split("@")[0], role, emailVerificationStatus: status === "PENDING_VERIFICATION" ? "UNVERIFIED" : "VERIFIED", onboardingStatus: source?.onboardingStatus ?? (role === "LEARNER" ? "NOT_STARTED" : "COMPLETED") }
}
function acceptTokens(payload: AuthPayload) {
  if (payload.accessToken) setAccessToken(payload.accessToken)
  if (payload.refreshToken) sessionStore.saveRefreshToken(payload.refreshToken)
}
declare global { interface Window { google?: { accounts: { id: { initialize: (config: { client_id: string; callback: (response: { credential: string }) => void }) => void; prompt: () => void } } } } }
async function googleCredential(): Promise<string> {
  if (!window.google) {
    await new Promise<void>((resolve, reject) => {
      const script = document.createElement("script")
      script.src = "https://accounts.google.com/gsi/client"
      script.async = true
      script.onload = () => resolve()
      script.onerror = () => reject(new Error("Could not load Google sign-in."))
      document.head.append(script)
    })
  }
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID
  if (!clientId) throw new Error("VITE_GOOGLE_CLIENT_ID is not configured.")
  return new Promise((resolve, reject) => {
    window.google!.accounts.id.initialize({ client_id: clientId, callback: (r) => r.credential ? resolve(r.credential) : reject(new Error("Google did not return an identity token.")) })
    window.google!.accounts.id.prompt()
    window.setTimeout(() => reject(new Error("Google sign-in was not completed.")), 120000)
  })
}

export const httpAuthRepository: AuthRepository = {
  async saveLearnerPreferences(_data: LearnerPreferences) { /* No preferences endpoint is defined by this backend contract. */ },
  async login(credentials: LoginCredentials): Promise<AuthResult> {
    const payload = await apiClient.post<AuthPayload>("/auth/login", credentials)
    acceptTokens(payload)
    sessionStore.saveEmail(credentials.email)
    return { user: userFrom(payload, { email: credentials.email }) }
  },
  async registerLearner(data: RegisterLearnerData): Promise<AuthResult> {
    const payload = await apiClient.post<AuthPayload>("/auth/register", { email: data.email, displayName: data.fullName, password: data.password })
    sessionStore.saveEmail(data.email)
    return { user: userFrom(payload, { email: data.email, displayName: data.fullName }) }
  },
  async verifyEmail(token: string) { await apiClient.post("/auth/verify-email", { token }); return true },
  async resendVerification(_email: string) { throw new Error("The current backend does not expose a resend-verification endpoint. Registration sends the verification email automatically.") },
  async forgotPassword(email: string) { await apiClient.post("/auth/forgot-password", { email }) },
  async resetPassword(token: string, newPassword: string) { await apiClient.post("/auth/reset-password", { token, newPassword }); setAccessToken(null); sessionStore.clearRefreshToken() },
  async loginWithGoogle(): Promise<AuthResult> {
    const idToken = await googleCredential()
    const payload = await apiClient.post<AuthPayload>("/auth/oauth/google", { idToken })
    acceptTokens(payload)
    const user = userFrom(payload)
    sessionStore.saveEmail(user.email)
    return { user }
  },
  async logout() { try { await apiClient.post("/auth/logout") } finally { setAccessToken(null); sessionStore.clearRefreshToken(); sessionStore.clearEmail() } },
  async getSession() {
    try { const payload = await refreshAccessToken(); return userFrom(payload) }
    catch { setAccessToken(null); sessionStore.clearRefreshToken(); return null }
  },
}
