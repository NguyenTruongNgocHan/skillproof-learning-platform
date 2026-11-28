import { sessionStore } from "@/storage/sessionStore"

const API_URL = import.meta.env.VITE_API_URL ?? "http://localhost:8080/api/v1"

export interface ApiProblem {
  code: string
  message: string
  fieldErrors?: Record<string, string>
}
export class ApiError extends Error {
  constructor(
    public status: number,
    public problem: ApiProblem,
  ) {
    super(problem.message)
  }
}

let accessToken: string | null = null
let refreshRequest: Promise<SessionResponse> | null = null
export function setAccessToken(token: string | null) {
  accessToken = token
}
export function getAccessToken() {
  return accessToken
}

async function request<T>(
  path: string,
  init: RequestInit = {},
  retry = true,
  timeoutMs = 30000,
): Promise<T> {
  const headers = new Headers(init.headers)
  if (init.body) headers.set("Content-Type", "application/json")
  if (accessToken) headers.set("Authorization", `Bearer ${accessToken}`)
  const response = await fetch(`${API_URL}${path}`, {
    ...init,
    headers,
    credentials: "include",
    signal: init.signal ?? AbortSignal.timeout(timeoutMs),
  })
  if (response.status === 401 && retry && accessToken && path !== "/auth/refresh") {
    try {
      await refreshAccessToken()
      return request<T>(path, init, false, timeoutMs)
    } catch (error) {
      setAccessToken(null)
      throw error
    }
  }
  if (!response.ok) {
    const raw: unknown = await response.json().catch(() => null)
    throw new ApiError(response.status, normalizeProblem(raw, response.status))
  }
  if (response.status === 204) return undefined as T

  const contentType = response.headers.get("content-type")
  const contentLength = response.headers.get("content-length")

  if (contentLength === "0" || !contentType?.includes("application/json")) {
    return undefined as T
  }

  return response.json() as Promise<T>
}

function normalizeProblem(value: unknown, status: number): ApiProblem {
  const body = value && typeof value === "object" ? (value as Record<string, unknown>) : {}
  const rawFields = body.fields ?? body.fieldErrors
  const fieldErrors = rawFields && typeof rawFields === "object"
    ? Object.fromEntries(
        Object.entries(rawFields as Record<string, unknown>)
          .filter(([, message]) => typeof message === "string")
          .map(([field, message]) => [field, String(message)]),
      )
    : undefined

  return {
    code: typeof body.code === "string" ? body.code : "REQUEST_FAILED",
    message:
      typeof body.message === "string" && body.message.trim()
        ? body.message
        : `The request could not be completed (${status}).`,
    ...(fieldErrors && Object.keys(fieldErrors).length ? { fieldErrors } : {}),
  }
}

export interface SessionResponse {
  accessToken: string | null
  refreshToken?: string | null
  expiresIn?: number
  accessExpiresAt?: string | null
  userId?: string
  role?: "LEARNER" | "ORGANIZER" | "ADMIN"
  status?: "PENDING_VERIFICATION" | "ACTIVE" | "DISABLED"
  user?: {
    id: string
    email: string
    displayName: string
    role: "LEARNER" | "ORGANIZER" | "ADMIN"
    status: "PENDING_VERIFICATION" | "ACTIVE" | "DISABLED"
    onboardingStatus: "NOT_STARTED" | "IN_PROGRESS" | "COMPLETED"
  }
}

export function refreshAccessToken(): Promise<SessionResponse> {
  const refreshToken = sessionStore.refreshToken()
  if (!refreshToken) return Promise.reject(new ApiError(401, { code: "NO_REFRESH_TOKEN", message: "Sign in again to continue." }))
  refreshRequest ??= request<SessionResponse>("/auth/refresh", { method: "POST", body: JSON.stringify({ refreshToken }) }, false)
    .then((session) => {
      setAccessToken(session.accessToken)
      if (session.refreshToken) sessionStore.saveRefreshToken(session.refreshToken)
      return session
    })
    .finally(() => {
      refreshRequest = null
    })
  return refreshRequest
}

export const apiClient = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, body?: unknown, headers?: Record<string, string>, timeoutMs = 30000) =>
    request<T>(
      path,
      {
        method: "POST",
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
      },
      true,
      timeoutMs,
    ),
  put: <T>(path: string, body: unknown) =>
    request<T>(path, {
      method: "PUT",
      body: JSON.stringify(body),
    }),
  delete: <T>(path: string) => request<T>(path, { method: "DELETE" }),
  patch: <T>(path: string, body: unknown) =>
    request<T>(path, {
      method: "PATCH",
      body: JSON.stringify(body),
    }),
}
