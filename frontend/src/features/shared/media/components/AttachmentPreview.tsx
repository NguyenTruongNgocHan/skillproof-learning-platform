import { useCallback, useEffect } from "react"
import { mediaApi } from "../api/mediaApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { useT } from "@/locales/index"
export function AttachmentPreview({ id, label }: { id: string; label: string }) {
  const t = useT()
  const file = useRemote(
    useCallback(async () => {
      const p = await mediaApi.playback(id)
      const response = await fetch(p.url, {
        headers: { Range: "bytes=0-0" },
        credentials: "omit",
        signal: AbortSignal.timeout(15000),
      })
      if (!response.ok) throw new Error(t("File unavailable"))
      await response.body?.cancel()
      return { ...p, mime: response.headers.get("content-type") ?? "application/octet-stream" }
    }, [id, t]),
  )
  const fileData = file.data
  const reloadFile = file.reload
  useEffect(() => {
    if (!fileData) return
    const timer = setTimeout(
      () => reloadFile(),
      Math.max(1000, new Date(fileData.expiresAt).getTime() - Date.now() - 30000),
    )
    return () => clearTimeout(timer)
  }, [fileData, reloadFile])
  return (
    <figure className="freeze-media">
      <RemoteState loading={file.loading} error={file.error} retry={file.reload} />
      {file.data && (
        <>
          {file.data.mime.startsWith("image/") ? (
            <img src={file.data.url} alt={label} loading="lazy" />
          ) : file.data.mime.startsWith("audio/") ? (
            <audio controls preload="none" src={file.data.url} />
          ) : file.data.mime.startsWith("video/") ? (
            <video controls preload="metadata" src={file.data.url} />
          ) : (
            <a href={file.data.url} target="_blank" rel="noreferrer">
              {t("Open document")}
            </a>
          )}
          <figcaption>
            {label} · {file.data.mime}
          </figcaption>
        </>
      )}
    </figure>
  )
}
