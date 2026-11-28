export interface MediaItem {
  sha256?: string
  id: string
  name: string
  filename?: string
  mediaType?: string
  mimeType: string
  size: number
  createdAt: string
  position?: number
}

export type MediaScope =
  | "AVATAR"
  | "ORGANIZATION"
  | "ISSUER"
  | "BRAND"
  | "COURSE_COVER"
  | "RESOURCE"
  | "LIBRARY"
  | "SUBMISSION"
  | "QUESTION"
