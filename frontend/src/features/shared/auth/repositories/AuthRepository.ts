import type {
  AuthResult,
  LearnerPreferences,
  LoginCredentials,
  RegisterLearnerData,
  User,
} from "@/features/shared/auth/types/auth.types"

export interface AuthRepository {
  saveLearnerPreferences(data: LearnerPreferences): Promise<void>
  login(credentials: LoginCredentials): Promise<AuthResult>
  registerLearner(data: RegisterLearnerData): Promise<AuthResult>
  verifyEmail(code: string): Promise<boolean>
  resendVerification(email: string): Promise<void>
  forgotPassword(email: string): Promise<void>
  resetPassword(token: string, newPassword: string): Promise<void>
  loginWithGoogle(): Promise<AuthResult>
  logout(): Promise<void>
  getSession(): Promise<User | null>
}
