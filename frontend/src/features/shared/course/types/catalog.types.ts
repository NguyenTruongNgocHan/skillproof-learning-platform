export interface CatalogCourse {
  id: string
  versionId: string
  versionNo: number
  organizationId: string | null
  slug: string
  title: string
  summary: string
  priceVnd: number
  certificationPriceVnd: number
  certificationProgramId: string | null
  coverMediaAssetId?: string | null
  domainTag?: string | null
  difficulty?: string | null
  skills?: string[]
  prerequisiteText?: string | null
  enrollmentCount?: number
  averageRating?: number | null
  reviewCount?: number
}
export interface SyllabusModule {
  id: string
  position: number
  title: string
  lessons: { id: string; position: number; title: string }[]
}
