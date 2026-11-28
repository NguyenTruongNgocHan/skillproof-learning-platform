import PageHeader from "@/layouts/PageHeader"
import type { ComponentProps } from "react"
export default function AdminPageHeader(props: ComponentProps<typeof PageHeader>) {
  return <PageHeader {...props} eyebrow={undefined} breadcrumb={undefined} />
}
