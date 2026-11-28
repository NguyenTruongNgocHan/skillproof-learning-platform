import { t, tx, hasMessage } from "@/locales/index"
import { useCallback, useEffect, useRef, useState } from "react"
import { ApiError } from "@/api/client/apiClient"
export function requestMessage(error: unknown): string {
  if (error instanceof ApiError) {
    const codeKey = `error.${error.problem.code}`
    const known = t(codeKey)
    if (known !== codeKey) return known
    const fields = Object.keys(error.problem.fieldErrors ?? {})
    if (fields.length)
      return t("Check the highlighted fields: {fields}", {
        fields: fields
          .map((field) => (t(`field.${field}`) === `field.${field}` ? field : t(`field.${field}`)))
          .join(", "),
      })
    const statusKey = `error.http.${error.status}`
    return t(statusKey) === statusKey
      ? t("Unable to complete the request")
      : t(statusKey, { code: error.problem.code })
  }
  if (error instanceof Error && hasMessage(error.message)) return tx(error.message)
  return t(
    error instanceof DOMException && error.name === "TimeoutError"
      ? "Request timed out"
      : "Unable to complete the request",
  )
}
export function useRemote<T>(loader: () => Promise<T>) {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(true)
  const [revision, setRevision] = useState(0)
  useEffect(() => {
    let active = true
    setLoading(true)
    setError("")
    setData(null)
    void loader()
      .then((value) => {
        if (active) setData(value)
      })
      .catch((e) => {
        if (active) setError(requestMessage(e))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [loader, revision])
  const reload = useCallback(() => setRevision((x) => x + 1), [])
  return { data, error, loading, reload }
}
export function useAction(onDone?: () => void) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState("")
  const [success, setSuccess] = useState("")
  const locked = useRef(false)
  const live = useRef(true)
  useEffect(() => {
    live.current = true
    return () => {
      live.current = false
    }
  }, [])
  async function run(action: () => Promise<unknown>, message = "Changes saved.") {
    if (locked.current) return false
    const active = document.activeElement
    const form =
      active instanceof HTMLElement && active.matches('button[type="submit"], input[type="submit"]')
        ? active.closest("form")
        : null
    locked.current = true
    setBusy(true)
    setError("")
    setSuccess("")
    try {
      await action()
      form?.dispatchEvent(new CustomEvent("workspace:saved", { bubbles: true }))
      if (live.current) {
        setSuccess(t(message))
        onDone?.()
      }
      return true
    } catch (e) {
      if (live.current) setError(requestMessage(e))
      return false
    } finally {
      locked.current = false
      if (live.current) setBusy(false)
    }
  }
  return { busy, error, success, run }
}
