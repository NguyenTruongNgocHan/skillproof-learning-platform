import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import type { MediaItem, MediaScope } from "@/features/shared/media/types/media.types"
import { libraryApi } from "@/features/shared/library/api/libraryApi"
import Button from "@/components/ui/Button"
import "../styles/media-panel.css"
import { useEffect, useState, useRef } from "react"
function Preview({ item, auto = false }: { item: MediaItem; auto?: boolean }) {
  useUiLocale()

  const [url, setUrl] = useState<string | null>(null)
  const [error, setError] = useState("")
  useEffect(() => {
    if (!auto) return
    let live = true
    mediaApi
      .playback(item.id)
      .then((link) => {
        if (live) setUrl(link.url)
      })
      .catch((e) => {
        if (live) setError(e instanceof Error ? e.message : "Preview failed")
      })
    return () => {
      live = false
    }
  }, [auto, item])
  useEffect(
    () => () => {
      if (url) URL.revokeObjectURL(url)
    },
    [url],
  )
  if (
    !item.mimeType.startsWith("image/") &&
    !item.mimeType.startsWith("video/") &&
    !item.mimeType.startsWith("audio/") &&
    item.mimeType !== "application/pdf"
  )
    return null
  return (
    <div className="v7-media-preview">
      <Button
        variant="ghost"
        onClick={() =>
          void mediaApi
            .playback(item.id)
            .then((link) => {
              setUrl(link.url)
              setError("")
            })
            .catch((e) => setError(e instanceof Error ? e.message : "Preview failed"))
        }
      >
        {tr("Preview")}
      </Button>
      {error && <span role="alert">{error}</span>}
      {url && item.mimeType.startsWith("image/") && (
        <img
          src={url}
          alt={item.name}
          loading="lazy"
          style={{ maxWidth: 240, maxHeight: 180, objectFit: "contain" }}
        />
      )}
      {url && item.mimeType.startsWith("audio/") && (
        <audio controls src={url} aria-label={item.name} />
      )}
      {url && item.mimeType === "application/pdf" && (
        <iframe title={item.name} src={url} style={{ width: "100%", height: 480, border: 0 }} />
      )}
      {url && item.mimeType.startsWith("video/") && (
        <video controls src={url} aria-label={item.name} style={{ maxWidth: "100%" }} />
      )}
    </div>
  )
}
export default function MediaPanel({
  scope,
  target,
  writable = false,
  onUploaded,
  onChanged,
  preferredId,
  onBusyChange,
  compact = false,
  evidenceType,
}: {
  scope: MediaScope
  target?: string
  writable?: boolean
  removable?: boolean
  onUploaded?: (item: MediaItem) => void
  onChanged?: () => void
  onBusyChange?: (busy: boolean) => void
  preferredId?: string
  compact?: boolean
  evidenceType?: string
}) {
  useUiLocale()

  const lastFile = useRef<File | null>(null)
  const pendingAsset = useRef<MediaItem | null>(null)
  const [uploadError, setUploadError] = useState(false)
  const [transfer, setTransfer] = useState(0)
  const [items, setItems] = useState<MediaItem[]>([]),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false)
  useEffect(() => {
    onBusyChange?.(busy)
    return () => onBusyChange?.(false)
  }, [busy, onBusyChange])
  useEffect(() => {
    if (preferredId) setItems([{ id: preferredId, name: preferredId, filename: preferredId, mimeType: "application/octet-stream", mediaType: "application/octet-stream", size: 0, createdAt: "" }])
    else setItems([])
    setError("")
    pendingAsset.current = null
    lastFile.current = null
    if ((scope === "RESOURCE" || scope === "LIBRARY") && target) {
      let active = true
      libraryApi.media(target).then((files) => { if (active) setItems(files) }).catch((cause: unknown) => {
        if (active) setError(cause instanceof Error ? cause.message : "Unable to load attached files.")
      })
      return () => { active = false }
    }
    if (scope === "ORGANIZATION" || scope === "ISSUER") {
      let active = true
      mediaApi.list(scope, target).then((files) => { if (active) setItems(files) }).catch((cause: unknown) => {
        if (active) setError(cause instanceof Error ? cause.message : "Unable to load uploaded files.")
      })
      return () => { active = false }
    }
  }, [scope, target, preferredId])
  async function upload(file: File) {
    if (busy) return
    lastFile.current = file
    setUploadError(false)
    setTransfer(0)
    setBusy(true)
    setError("")
    try {
      const item = pendingAsset.current ?? await mediaApi.direct(scope, target, file, setTransfer)
      pendingAsset.current = item
      const nextPosition = items.reduce((max, current) => Math.max(max, current.position ?? 0), 0) + 1
      await mediaApi.finalizeUpload(scope, target, item, evidenceType, nextPosition)
      setItems((prev) => [item, ...prev])
      onUploaded?.(item)
      onChanged?.()
      pendingAsset.current = null
      lastFile.current = null
    } catch (e) {
      setUploadError(true)
      setError(e instanceof Error ? e.message : "Upload failed")
    } finally {
      setBusy(false)
    }
  }
  return (
    <div className={`v7-media v7-media-panel${compact ? " v7-media--review" : ""}`}>
      {busy && (
        <p role="status">
          {tr("Uploading")}
          {transfer}
          {tr("% · validating file before attachment…")}
        </p>
      )}
      {!compact && (
        <h3>
          {scope === "AVATAR" || scope === "BRAND" || scope === "COURSE_COVER"
            ? tr("Profile image")
            : scope === "ORGANIZATION" || scope === "ISSUER"
              ? tr("Organization documents")
              : tr("Lesson attachments")}
        </h3>
      )}
      {writable && (
        <label className="v7-media-upload-label">
          {tr("Choose a file (up to")}
          {scope === "BRAND" || scope === "COURSE_COVER" ? "10" : "500"} {tr("MB)")}
          <input
            type="file"
            disabled={busy}
            accept={
              scope === "AVATAR" || scope === "BRAND" || scope === "COURSE_COVER"
                ? "image/png,image/jpeg,image/webp"
                : scope === "ORGANIZATION" || scope === "ISSUER"
                  ? "application/pdf,image/png,image/jpeg,image/webp"
                  : "image/png,image/jpeg,image/webp,application/pdf,video/mp4,video/webm,audio/mpeg,audio/wav"
            }
            onChange={(e) => {
              const f = e.target.files?.[0]
              if (f) void upload(f)
              e.target.value = ""
            }}
          />
        </label>
      )}
      {uploadError && lastFile.current && !busy && (
        <div className="sporg-actions">
          <Button variant="outline" onClick={() => void upload(lastFile.current!)}>
            {tr("Retry upload")}
          </Button>
          <Button
            variant="ghost"
            onClick={() => {
              lastFile.current = null
              setUploadError(false)
              setError("")
            }}
          >
            {tr("Discard upload")}
          </Button>
        </div>
      )}
      {busy && <p role="status">{tr("Uploading file…")}</p>}
      {error && (
        <p role="alert" className="org-error">
          {error}
        </p>
      )}
      {items.length === 0 ? (
        <p>{tr("No files uploaded yet.")}</p>
      ) : (
        <ul className="v7-media-list">
          {items.map((item) => (
            <li key={item.id} className="v7-media-row">
              {!compact && (
                <Preview
                  item={item}
                  auto={scope === "AVATAR" && item.id === (preferredId ?? items[0]?.id)}
                />
              )}
              {compact && (
                <span className="sporg-review-file-icon" aria-hidden="true">
                  {item.mimeType.startsWith("image/")
                    ? "▧"
                    : item.mimeType === "application/pdf"
                      ? "▤"
                      : "▣"}
                </span>
              )}
              <div className="v7-media-file-info">
                <Button
                  variant="outline"
                  onClick={() =>
                    void mediaApi
                      .save(item)
                      .catch((e) => setError(e instanceof Error ? e.message : "Download failed"))
                  }
                >
                  <span className="v7-media-file-name" title={item.name}>
                    {item.name}
                  </span>

                  <span className="v7-media-file-size">
                    {(item.size / 1024 / 1024).toFixed(1)} {tr("MB ↓")}
                  </span>
                </Button>
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
