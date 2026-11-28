const REFRESH_TOKEN_KEY = "skillproof.refreshToken"
const EMAIL_KEY = "skillproof.email"

function read(key: string): string | null {
  try {
    return window.sessionStorage.getItem(key)
  } catch {
    return null
  }
}

function write(key: string, value: string): void {
  try {
    window.sessionStorage.setItem(key, value)
  } catch {
    // The in-memory access token can still serve the current tab if storage is blocked.
  }
}

function remove(key: string): void {
  try {
    window.sessionStorage.removeItem(key)
  } catch {
    // Storage cleanup must not prevent logout or password reset from completing.
  }
}

export const sessionStore = {
  refreshToken: () => read(REFRESH_TOKEN_KEY),
  saveRefreshToken: (token: string) => write(REFRESH_TOKEN_KEY, token),
  clearRefreshToken: () => remove(REFRESH_TOKEN_KEY),
  email: () => read(EMAIL_KEY),
  saveEmail: (email: string) => write(EMAIL_KEY, email),
  clearEmail: () => remove(EMAIL_KEY),
}
