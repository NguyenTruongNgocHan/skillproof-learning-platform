import { requestMessage } from "@/hooks/useRemote"
import { t } from "@/locales/index"
export function organizerError(
  error: unknown,
  fallback = "The action could not be completed.",
): string {
  return error ? requestMessage(error) : t(fallback)
}
