import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useState } from "react"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import type { MediaItem } from "@/features/shared/media/types/media.types"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"

export function OrganizationBrandingPanel({ organizationId }: { organizationId: string }) {
  useUiLocale()
  const [logo, setLogo] = useState("")
  const [cover, setCover] = useState("")
  const [uploaded, setUploaded] = useState<MediaItem[]>([])
  const action = useAction()
  function remember(item: MediaItem) {
    setUploaded((items) => [item, ...items])
    if (!logo) setLogo(item.id)
    else setCover(item.id)
  }
  return <section className="sporg-card">
    <h2>{tr("Organization branding")}</h2>
    <p>{tr("Upload public logo and cover images, select both, then apply them. Existing branding cannot be loaded because the current backend has no branding read endpoint.")}</p>
    <MediaPanel scope="BRAND" target={organizationId} writable onUploaded={remember} />
    <ActionNotice {...action} />
    {[{ label: tr("Logo"), value: logo, set: setLogo }, { label: tr("Cover"), value: cover, set: setCover }].map((field) => <label key={field.label}>{field.label}<select value={field.value} onChange={(event) => field.set(event.target.value)}><option value="">{tr("No image")}</option>{uploaded.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>)}
    <Button disabled={action.busy} onClick={() => void action.run(() => mediaApi.setOrganizationBrand(organizationId, logo || null, cover || null), tr("Branding updated."))}>{tr("Apply branding")}</Button>
  </section>
}
