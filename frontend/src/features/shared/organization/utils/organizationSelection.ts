import type { Organization } from "../types/organization.types"

export function selectOrganizations(
  all: Organization[],
  accountId: string,
  preferredId: string | null,
) {
  const approved = all.filter((item) => item.status === "APPROVED")
  const owned = all.find((item) => item.ownerUserId === accountId) ?? null
  return {
    approved,
    owned,
    pending: owned && owned.status !== "APPROVED" ? owned : null,
    selected:
      all.find(
        (item) => item.id === preferredId && ["APPROVED", "SUSPENDED"].includes(item.status),
      ) ??
      approved[0] ??
      all.find((item) => item.status === "SUSPENDED") ??
      null,
  }
}
