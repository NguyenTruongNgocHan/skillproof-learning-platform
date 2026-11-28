import type {
  ApplicationRevision,
  Authority,
  Invitation,
  Member,
  Organization,
  OrganizationApplication,
} from "@/features/shared/organization/types/organization.types"
import { apiClient } from "@/api/client/apiClient"
const e = encodeURIComponent
type Row = Record<string, unknown>
const value = (input: unknown, fallback = "") => (input == null ? fallback : String(input))
const nullableValue = (input: unknown) => (input == null ? null : String(input))
const profile = (data: OrganizationApplication) => ({
  legalName: data.legalName,
  displayName: data.displayName,
  websiteUrl: data.website ?? null,
  industry: data.industry ?? null,
  countryCode: data.country ?? null,
  registrationNumber: data.registrationNumber ?? null,
  contactName: data.contactName ?? data.displayName,
  contactEmail: data.contactEmail ?? null,
  contactPhone: data.contactPhone ?? null,
})
export type InvitationPreview = {
  organizationId: string
  organizationName: string
  status: Invitation["status"]
  expiresAt: string
}
export const organizationApi = {
  async saveDraft(data: OrganizationApplication) {
    const orgs = await organizationApi.mine()
    const org = orgs[0]
    if (!org) return organizationApi.create(data)
    return apiClient.put<{ revisionId: string }>(
      `/organizations/${e(org.id)}/revision`,
      profile(data),
    ) as unknown as Promise<Organization>
  },
  async submit() {
    const org = (await organizationApi.mine())[0]
    if (!org) throw new Error("Create the organization profile before submitting it.")
    return apiClient.post(
      `/organizations/${e(org.id)}/submit-review`,
    ) as unknown as Promise<Organization>
  },
  previewInvitation: (token: string): Promise<InvitationPreview> =>
    apiClient.get(`/organization-invitations/${e(token)}`),
  acceptInvitation: (token: string) =>
    apiClient.post<void>("/organization-invitations/accept", { token }),
  async mine() {
    const rows = await apiClient.get<Row[]>("/organizations")
    return rows.map((row) => ({
      id: value(row.id ?? row.organization_id),
      ownerUserId: value(row.owner_user_id),
      currentRevisionId: nullableValue(row.current_revision_id),
      displayName: value(row.display_name),
      legalName: value(row.legal_name),
      website: nullableValue(row.website_url),
      industry: value(row.industry),
      country: value(row.country_code),
      registrationNumber: nullableValue(row.registration_number),
      contactName: value(row.contact_name),
      contactEmail: value(row.contact_email),
      contactPhone: nullableValue(row.contact_phone),
      status: value(row.status, "DRAFT") as Organization["status"],
      reviewReason: nullableValue(row.review_reason),
      createdAt: value(row.created_at),
      updatedAt: value(row.updated_at),
    }))
  },
  memberships: () => organizationApi.mine(),
  resubmit: async (data: OrganizationApplication) => {
    const org = (await organizationApi.mine())[0]
    if (!org) throw new Error("Create an organization profile first.")
    await apiClient.put(`/organizations/${e(org.id)}/revision`, profile(data))
    await apiClient.post(`/organizations/${e(org.id)}/submit-review`)
    return org
  },
  async create(data: OrganizationApplication) {
    const result = await apiClient.post<{ organizationId: string }>("/organizations", profile(data))
    return {
      id: result.organizationId,
      ownerUserId: "",
      legalName: data.legalName,
      displayName: data.displayName,
      website: data.website ?? null,
      industry: data.industry,
      country: data.country,
      registrationNumber: data.registrationNumber ?? null,
      contactName: data.contactName,
      contactEmail: data.contactEmail,
      contactPhone: data.contactPhone ?? null,
      status: "DRAFT",
      reviewReason: null,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    }
  },
  update: (
    id: string,
    data: Pick<OrganizationApplication, "displayName" | "website" | "industry" | "contactPhone">,
  ) =>
    apiClient.put<{ revisionId: string }>(
      `/organizations/${e(id)}/revision`,
      profile(data as OrganizationApplication),
    ) as unknown as Promise<Organization>,
  async applicationRevisions(id: string): Promise<ApplicationRevision[]> {
    const rows = await apiClient.get<Row[]>(`/organizations/${e(id)}/revisions`)
    return rows.map((row) => ({
      id: value(row.id),
      organizationId: value(row.organization_id),
      revisionNo: Number(row.revision_no ?? 0),
      legalName: value(row.legal_name),
      displayName: value(row.display_name),
      website: nullableValue(row.website_url),
      industry: value(row.industry),
      country: value(row.country_code),
      registrationNumber: nullableValue(row.registration_number),
      contactName: value(row.contact_name),
      contactEmail: value(row.contact_email),
      contactPhone: nullableValue(row.contact_phone),
      status: value(row.status) as ApplicationRevision["status"],
      reviewerUserId: nullableValue(row.reviewer_user_id),
      reviewReason: nullableValue(row.decision_reason),
      submittedAt: value(row.submitted_at),
      reviewedAt: nullableValue(row.decided_at),
    }))
  },
  async members(id: string): Promise<Member[]> {
    const rows = await apiClient.get<Row[]>(`/organizations/${e(id)}/members`)
    return Promise.all(
      rows.map(async (row) => {
        const membershipId = String(row.membership_id ?? row.id ?? "")
        const grants = membershipId
          ? await apiClient.get<Row[]>(
              `/organizations/${e(id)}/members/${e(membershipId)}/authorities`,
            )
          : []
        return {
          membership_id: membershipId,
          user_id: String(row.user_id ?? ""),
          email: String(row.email ?? ""),
          active: String(row.status ?? "").toUpperCase() === "ACTIVE",
          grants: grants
            .filter((grant) => grant.active === true)
            .map((grant) => String(grant.authority) as Authority),
        }
      }),
    )
  },
  grant: (org: string, membership: string, authority: Authority, active: boolean) =>
    active
      ? apiClient.put(`/organizations/${e(org)}/members/${e(membership)}/authorities`, {
          authority,
        })
      : apiClient.post(
          `/organizations/${e(org)}/members/${e(membership)}/authorities/${e(authority)}/revoke`,
        ),
  grantCourse: (org: string, membership: string, courseId: string, permission: string) =>
    apiClient.put(
      `/organizations/${e(org)}/members/${e(membership)}/courses/${e(courseId)}/permissions`,
      { permission },
    ),
  revokeCourse: (org: string, membership: string, courseId: string, permission: string) =>
    apiClient.post(
      `/organizations/${e(org)}/members/${e(membership)}/courses/${e(courseId)}/permissions/${e(permission)}/revoke`,
    ),
  async removeMember(id: string, memberUserId: string) {
    const members = await organizationApi.members(id)
    const member = members.find((row) => row.user_id === memberUserId)
    if (!member) throw new Error("Organization membership is no longer active.")
    return apiClient.post(`/organizations/${e(id)}/members/${e(member.membership_id)}/remove`)
  },
  async invitations(id: string): Promise<Invitation[]> {
    const rows = await apiClient.get<Row[]>(`/organizations/${e(id)}/invitations`)
    return rows.map((row) => ({
      id: value(row.id),
      organizationId: value(row.organization_id, id),
      email: value(row.email ?? row.invitee_email),
      status: value(row.status) as Invitation["status"],
      expiresAt: value(row.expires_at),
      createdAt: value(row.created_at),
    }))
  },
  invite: (id: string, email: string) =>
    apiClient.post<Invitation>(`/organizations/${e(id)}/invitations`, { email }),
  revokeInvitation(organizationId: string, invitationId: string) {
    return apiClient.post(
      `/organizations/${e(organizationId)}/invitations/${e(invitationId)}/revoke`,
    )
  },
  async resendInvitation(organizationId: string, invitationId: string): Promise<Invitation> {
    return apiClient.post(
      `/organizations/${e(organizationId)}/invitations/${e(invitationId)}/resend`,
    )
  },
  can: async (_id: string, _authority: Authority) => ({ allowed: false }),
}
