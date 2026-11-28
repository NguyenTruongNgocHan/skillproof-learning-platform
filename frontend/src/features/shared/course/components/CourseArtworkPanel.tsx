import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useState } from "react"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import type { MediaItem } from "@/features/shared/media/types/media.types"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"

export function CourseArtworkPanel({ versionId }: { versionId: string }) {
  useUiLocale()
  const [cover, setCover] = useState("")
  const [uploaded, setUploaded] = useState<MediaItem[]>([])
  const action = useAction()
  return <section className="sporg-card">
    <h2>{tr("Course cover")}</h2>
    <p>{tr("The cover image belongs to this course version. Upload an image, then apply it to the version.")}</p>
    <MediaPanel scope="COURSE_COVER" target={versionId} writable onUploaded={(item) => { setUploaded((items) => [item, ...items]); setCover(item.id) }} />
    <ActionNotice {...action} />
    <label>{tr("Catalog image")}<select value={cover} onChange={(e) => setCover(e.target.value)}>
      <option value="">{tr("No cover")}</option>
      {uploaded.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
    </select></label>
    <Button disabled={action.busy} onClick={() => void action.run(() => mediaApi.setCourseCover(versionId, cover || null), tr("Cover updated."))}>{tr("Apply cover")}</Button>
  </section>
}
