/** Frontend view model normalized from the learner certificate API response. */
export interface Certificate {
  id: string
  serialNumber: string
  programName: string
  status: "PENDING" | "ISSUED" | "REVOKED" | "EXPIRED" | string
  issuedAt: string | null
  organizationName: string
  courseVersionId: string
}
